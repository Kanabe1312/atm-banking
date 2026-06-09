# Code review — ATM Banking (iter. 2)

Capstone 1 din `aplicatie-finala/1-atm-banking`. Soluția trăiește acum în
repo-ul separat `alex-atm-bank/atm-multithreading/src/ATM_Banking/`.

Față de iterația trecută: ai adăugat `Main.java`, ai pornit monitorul ca
daemon, ai calculat OK / FAIL / total mișcat. Aplicația **se compilează,
rulează și trece R1–R6 funcțional.**

---

## Verificare la rulare

```
$ javac ATM_Banking/*.java && time java ATM_Banking.Main
=== Sumar ===
OK: 7  FAIL: 1  Total moved: 2350
AC-1001: 1400  AC-1002: 1050  AC-1003: 1300
real  ~0.5s
```

Conservare: 3500 (initial) + 550 (depozite OK) − 300 (retrageri OK) = 3750
= 1400 + 1050 + 1300. ✅

---

## Cerințe vs. soluție

| R  | Cerință                          | Status | Notă |
|----|----------------------------------|--------|------|
| R1 | Procesare paralelă               | ✅     | ~500 ms ≪ 8×150 ms = 1200 ms |
| R2 | Solduri ≥ 0                      | ✅     | `withdraw` returnează false dacă nu sunt fonduri |
| R3 | Tranzacții FAIL                  | ✅     | tx #4 → `FAIL: 1`; AC-1002 nu pierde nimic din ea, soldul rămâne disponibil pentru tx ulterioare |
| R4 | Monitor periodic                 | ⚠️     | funcționează, **dar mesajul nu conține `[monitor]`** cum cere README |
| R5 | Monitorul nu blochează închiderea| ✅     | `setDaemon(true)` — programul iese în shell |
| R6 | Sumar final                      | ✅     | OK / FAIL / total / 3 solduri, matematica e ok |

Singurul R care strict pică verificarea literală din README e R4 (din
cauza textului mesajului).

---

## Ce e bine (iterația asta)

- `Main.java` are flow corect: conturi → statistics → monitor daemon →
  executor → submit → colect future-uri → sumar.
- `monitor.setDaemon(true)` înainte de `start()` — corect, ordinea contează.
- Calculezi `ok` / `fail` / `totalMoved` într-un singur for peste future-uri.
  `futures.get(i).get()` e blocking → momentul calculului e deja
  thread-safe în main thread.
- `ExecutorService` cu pool fix de 4 e o alegere bună pentru 8 task-uri.

---

## Probleme rămase din review-ul anterior

### 1. Mesajul monitorului — `[monitor]` lipsește (singurul fix obligatoriu pentru R4)

```java
// MonitorTask.java:21
System.out.println("monitor");
```

README zice literal:

> intre prima si ultima linie de "[monitor]"

Fix:

```java
System.out.println("[monitor] processed=" + statistics.getProcessed()
        + " AC-1001=" + accounts.get(0).getBalance()
        + " AC-1002=" + accounts.get(1).getBalance()
        + " AC-1003=" + accounts.get(2).getBalance());
```

(Sau orice format care conține `[monitor]` și soldurile.)

### 2. `Account.transfer()` nu e synchronized

```java
// Account.java:29
public boolean transfer(Account destination, int amount) {
    if (withdraw(amount)) {           // lock pe `this`
        destination.deposit(amount);  // alt lock — gap între cele două
        return true;
    }
    return false;
}
```

Între `withdraw` și `deposit` monitorul poate prinde o stare în care banii
au plecat din sursă dar n-au ajuns la destinație. R2 ține în continuare
(`from` rămâne ≥ 0), dar instantaneul văzut de monitor poate părea ciudat.

**Fix:**
```java
public synchronized boolean transfer(Account destination, int amount) {
    if (withdraw(amount)) {
        destination.deposit(amount);
        return true;
    }
    return false;
}
```

Lock-ul reentrant face ca apelul intern `withdraw` să nu se blocheze pe el
însuși.

### 3. `Account.getBalance()` nu e synchronized — vizibilitate

```java
// Account.java:15
public int getBalance() { return balance; }
```

Threadul monitor poate citi valori vechi din cache, pentru că nu există
happens-before între scrierile din `deposit/withdraw` și citirea din
monitor. La nivel funcțional pe x86 ai văzut valori bune, dar JLS nu
garantează.

**Fix:**
```java
public synchronized int getBalance() { return balance; }
```

(`volatile` ar fi alternativa, dar vine în lecția 02.)

### 4. `Statistics` rămâne cu doar `processed`

Nu e bug — ai mutat `ok`/`fail`/`totalMoved` în Main, ca variabile locale.
Funcțional ok pentru R6.

Limitarea: monitorul nu poate afișa OK/FAIL **în timp ce rulează**, doar
numărul de tranzacții procesate. Dacă vrei și asta, mută numărătorii
înapoi în `Statistics` (vezi schema din review-ul anterior, #4).

**Subtilitate semantică:** în `TransactionTask.java:37`,
`statistics.incrementProcessed()` se apelează **indiferent dacă OK sau
FAIL**. Deci `Processed: N` în monitor înseamnă "atinse", nu "reușite".
Pe rularea curentă vei vedea `Processed: 8` la final, dar dintre cele 8
una a eșuat. Dacă vrei `Processed` = `OK`, mută `incrementProcessed()`
doar pe ramurile unde `result == true`.

Opțional, nu blocant.

---

## Observații pe `Main.java`

### 5. `Thread.sleep(150)` după `executor.shutdown()`

```java
// Main.java:96-97
executor.shutdown();
Thread.sleep(150);
```

Observație obiectivă: la momentul `shutdown()`, toate `futures.get(i).get()`
s-au întors deja (sunt blocking) → toate cele 8 task-uri s-au terminat.
**Sleep-ul nu e necesar pentru corectitudine.** Probabil l-ai pus să prindă
ultima raportare a monitorului înainte de sumar, dar asta nu e fiabil
(monitor sleep-uie 100 ms; 150 ms îl prinde uneori, alteori nu).

Două variante curate:

```java
// a) elimină sleep-ul (cea mai onestă opțiune)
executor.shutdown();

// b) așteaptă explicit terminarea, dacă ai paranoia
executor.shutdown();
executor.awaitTermination(2, TimeUnit.SECONDS);
```

### 6. `throws Exception` pe `main`

```java
public static void main(String[] args) throws Exception {
```

Pentru lecția 01 e ok. Pe viitor, `try/catch` pe `InterruptedException`
și pe `ExecutionException` (de la `future.get()`) e mai expresiv — fiecare
spune ce poate merge prost.

### 7. Print debug `Numar tranzactii: 8`

```java
// Main.java:59
System.out.println("Numar tranzactii: " + transactions.size());
```

Util pentru tine în timpul dezvoltării, dar README nu îl cere și nici sumarul
final nu îl referă. Pe livrabilul curat, scoate-l (sau mută-l într-o ramură
de debug). Minor.

### 8. Comentariile inline în română — păstrează-le sau scoate-le

```java
Statistics statistics = new Statistics();//tine minte cate tranzactii auu fost procesate
Thread monitor =new Thread(new MonitorTask(accounts,statistics));//monitoriu
monitor.setDaemon(true);//secundar deaia e deamon ,cand main stop,stop si el
```

E ok ca notițe pentru tine, dar pe viitor numele claare de variabilă +
metode bine numite înlocuiesc majoritatea comentariilor. Și ar trebui
spațiu după `//`. Strict cosmetic.

---

## Mici stilistice (opțional)

- `package ATM_Banking` — convenția Java cere lowercase (`atm_banking`).
- Câmpurile din `Account`, `Transaction`, `MonitorTask`, `TransactionTask`,
  `Statistics` sunt setate doar în constructor și nu se mai schimbă. Marchează-le
  `final` (`private final String id;` etc.) — compilator-ul îți garantează că
  nimeni nu le mai modifică din greșeală.
- `Account` / `Transaction` n-au `toString()` — un sumar / log se citește
  mai ușor cu el.
- Switch-ul din `TransactionTask` poate primi `default -> throw new
  IllegalStateException(...);` ca să prinzi tipuri noi adăugate uitate.

---

## TODO

Ordonat după impact:

1. ✏️ **Mesajul `[monitor]`** în `MonitorTask.run()` (singurul blocker
   pentru R4 strict).
2. ✏️ `Account.transfer()` → `synchronized`.
3. ✏️ `Account.getBalance()` → `synchronized`.
4. ✏️ Scoate `Thread.sleep(150)` din `Main` (sau înlocuiește cu
   `awaitTermination`).
5. ✏️ Scoate print-ul de debug `Numar tranzactii: 8`.

Opțional, dacă vrei să rafinezi:

- Decide semantica `processed`: "atinse" (cum e acum) sau "OK" (mută
  `incrementProcessed()` doar pe ramura cu `result == true`).
- Mută `ok`/`fail`/`totalMoved` în `Statistics` ca să le poată vedea și
  monitorul în timpul rulării.
- Folosește `try/catch` în loc de `throws Exception`.
- Marchează câmpurile imutabile cu `final`.

---

## Verificare după fix-uri

Rulează de ~5–10 ori:

- timp total < 1200 ms (R1),
- toate soldurile ≥ 0 (R2),
- în sumar `FAIL = 1` și AC-1002 nu pierde cei 1500 din tx #4 (R3),
- apar minim 2 linii care **conțin** `[monitor]` (R4),
- shell-ul revine fără să atârne (R5),
- conservare: `3500 + depozite_OK − retrageri_OK = sumă_solduri_finale` (R6).
