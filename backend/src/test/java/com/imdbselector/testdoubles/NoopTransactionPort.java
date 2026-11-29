package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.TransactionPort;

import java.util.function.Supplier;

public final class NoopTransactionPort implements TransactionPort {
    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return work.get();
    }
}
