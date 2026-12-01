package com.imdbselector.application.port.out;

import java.util.function.Supplier;

@FunctionalInterface
public interface TransactionPort {
    <T> T inTransaction(Supplier<T> work);

    default void inTransaction(Runnable work) {
        inTransaction(() -> {
            work.run();
            return null;
        });
    }
}
