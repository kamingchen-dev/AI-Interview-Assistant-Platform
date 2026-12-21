package interview.guide.common.transaction;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Supplier;

/**
 * Small scope service executors to avoid similar internal calls leading to invalidation of the note of the transaction.
 */
@Service
public class TransactionalExecutor {

    @Transactional(rollbackFor = Exception.class)
    public void run(Runnable action) {
        action.run();
    }

    @Transactional(rollbackFor = Exception.class)
    public <T> T call(Supplier<T> action) {
        return action.get();
    }

    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public void runRequiresNew(Runnable action) {
        action.run();
    }

    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public <T> T callRequiresNew(Supplier<T> action) {
        return action.get();
    }
}
