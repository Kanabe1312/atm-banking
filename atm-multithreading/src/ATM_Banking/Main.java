package ATM_Banking;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class Main {

    public static void main(String[] args)  throws Exception {

        Account ac1001 = new Account("AC-1001", 1000);
        Account ac1002 = new Account("AC-1002", 500);
        Account ac1003 = new Account("AC-1003", 2000);

        List<Transaction> transactions = new ArrayList<>();

        transactions.add(
                new Transaction(1, TransactionType.WITHDRAW, ac1001,
                        null, 200)
        );

        transactions.add(
                new Transaction(2, TransactionType.TRANSFER,
                        ac1001, ac1002, 300)
        );

        transactions.add(
                new Transaction(3, TransactionType.DEPOSIT, null,
                        ac1003, 500)
        );

        transactions.add(
                new Transaction(4, TransactionType.WITHDRAW,
                        ac1002, null, 1500)
        );

        transactions.add(
                new Transaction(5, TransactionType.TRANSFER, ac1003,
                        ac1001, 1000)
        );

        transactions.add(
                new Transaction(6, TransactionType.WITHDRAW,
                        ac1001, null, 100)
        );

        transactions.add(
                new Transaction(7, TransactionType.DEPOSIT,
                        null, ac1002, 50)
        );

        transactions.add(
                new Transaction(8, TransactionType.TRANSFER
                        , ac1003, ac1002, 200)
        );

        System.out.println("Numar tranzactii: " + transactions.size());

        Statistics statistics = new Statistics();//tine minte cate tranzactii auu fost procesate

        List<Account> accounts = new ArrayList<>();

        accounts.add(ac1001);
        accounts.add(ac1002);
        accounts.add(ac1003);

        Thread monitor =new Thread(new MonitorTask(accounts,statistics));//monitoriu

        monitor.setDaemon(true);//secundar deaia e deamon ,cand main stop,stop si el
        monitor.start();

        ExecutorService executor = Executors.newFixedThreadPool(4);
        List<Future<Boolean>> futures = new ArrayList<>();

        int totalMoved = 0;
        for (Transaction transaction : transactions) {
            Future<Boolean> future = executor.submit(new TransactionTask(transaction, statistics));//stie ce transactie se executa,ia task si da la unu dintre cei 4 lucratori
            futures.add(future);
        }

        int ok = 0;
        int fail = 0;

        for(int i = 0; i < transactions.size(); i++) {
            boolean result = futures.get(i).get();
            if(result) {
                ok++;
                totalMoved+=transactions.get(i).getAmount();
            }else {
                fail++;
            }
        }

        executor.shutdown();
        Thread.sleep(150);
        System.out.println();
        System.out.println("=== Sumar ===");

        System.out.println("OK: " + ok);
        System.out.println("FAIL: " + fail);
        System.out.println("Total moved: " + totalMoved );

        System.out.println("AC-1001: " + ac1001.getBalance());
        System.out.println("AC-1002: " + ac1002.getBalance());
        System.out.println("AC-1003: " + ac1003.getBalance());
    }





}