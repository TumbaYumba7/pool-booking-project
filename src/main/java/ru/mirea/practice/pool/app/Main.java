package ru.mirea.practice.pool.app;

import ru.mirea.practice.pool.adapter.InMemoryPoolRepository;
import ru.mirea.practice.pool.adapter.JdbcPoolRepository;
import ru.mirea.practice.pool.domain.Booking;
import ru.mirea.practice.pool.domain.Client;
import ru.mirea.practice.pool.domain.OperationResult;
import ru.mirea.practice.pool.domain.TrainingSession;
import ru.mirea.practice.pool.port.PoolRepository;
import ru.mirea.practice.pool.service.BookingService;
import ru.mirea.practice.pool.service.VisitService;

import java.util.List;

public final class Main {
    private Main() { }

    public static void main(String[] args) {
        int exitCode = run(args);
        if (exitCode != 0) System.exit(exitCode);
    }

    private static int run(String[] args) {
        PoolRepository repository = repositoryFromEnvironment();
        var bookingService = new BookingService(repository);
        var visitService = new VisitService(repository);
        if (args.length == 0) {
            var booking = bookingService.create(1, 10);
            int exitCode = printBooking(booking);
            if (exitCode == 0 && repository instanceof InMemoryPoolRepository) {
                return printResult(visitService.register(booking.value().orElseThrow().id(), true));
            }
            return exitCode;
        }
        try {
            if (args.length == 3 && args[0].equalsIgnoreCase("book")) {
                return printBooking(bookingService.create(Long.parseLong(args[1]), Long.parseLong(args[2])));
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("visit")) {
                long bookingId = Long.parseLong(args[1]);
                if (!args[2].equalsIgnoreCase("true") && !args[2].equalsIgnoreCase("false")) {
                    System.err.println("Укажите true для допуска или false для отказа.");
                    return 2;
                }
                if (repository instanceof InMemoryPoolRepository) {
                    System.err.println("Команда visit требует подключения к PostgreSQL. Для демонстрации вызовите run.ps1 без параметров.");
                    return 2;
                }
                return printResult(visitService.register(bookingId, Boolean.parseBoolean(args[2])));
            }
        } catch (NumberFormatException ex) {
            System.err.println("Идентификаторы должны быть целыми числами.");
            return 2;
        }
        System.err.println("Использование: run.ps1 [book <clientId> <sessionId> | visit <bookingId> <true|false>]");
        return 2;
    }

    private static int printBooking(OperationResult<Booking> result) {
        int exitCode = printResult(result);
        result.value().ifPresent(booking -> System.out.println("ID записи: " + booking.id()));
        return exitCode;
    }

    private static int printResult(OperationResult<?> result) {
        if (result.success()) {
            System.out.println(result.message());
            return 0;
        }
        System.err.println(result.message());
        return 1;
    }

    private static PoolRepository repositoryFromEnvironment() {
        String url = System.getenv("POOL_JDBC_URL");
        if (url != null && !url.isBlank())
            return new JdbcPoolRepository(url, System.getenv("POOL_DB_USER"), System.getenv("POOL_DB_PASSWORD"));
        return new InMemoryPoolRepository(
                List.of(new Client(1, "Иванов Иван Иванович", true, "", "")),
                List.of(new TrainingSession(10, 1, 1, 1, 2, true)));
    }
}
