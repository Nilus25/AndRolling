package com.imdbselector.application.port.out;

import java.util.List;
import java.util.function.Function;

public interface AsyncCatalogResolutionExecutor {

    interface RatePermit {
        void acquire();

        void pauseSeconds(int seconds);
    }

    RatePermit createRatePermit(int requestsPerSecond);

    <I, O> List<O> runConcurrentBatch(
            List<I> inputs,
            int maxWorkers,
            String threadNamePrefix,
            Function<I, O> task
    );
}
