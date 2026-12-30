import me.zhanghai.android.files.provider.github.client.GitHubRequestPacer;
import java.io.InterruptedIOException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class GitHubRequestPacerTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    private static class FakeTime implements GitHubRequestPacer.Clock, GitHubRequestPacer.Sleeper {
        long now;
        @Override public long nowMillis() { return now; }
        @Override public void sleep(long millis) { now += millis; }
    }
    public static void main(String[] args) throws IOException {
        FakeTime time = new FakeTime();
        GitHubRequestPacer pacer = new GitHubRequestPacer(time);
        List<Long> requests = new ArrayList<>();
        List<Long> notices = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            pacer.acquire(true, time, notices::add);
            long start = time.now;
            if (i > 0) check(start - requests.get(i-1) >= 1100L, "write spacing");
            if (i >= 450) check(start - requests.get(i-450) >= 3_600_000, "hourly cap");
            requests.add(start);
            // Simulate network time; pacing is measured from completion, not request start.
            time.now += 19;
            pacer.release(true);
        }
        check(notices.contains(0L), "long paced wait resumes");
        check(notices.stream().anyMatch(x -> x > 100_000), "hourly delay reported");
        for (int i = 0; i < requests.size(); i++) {
            long last = requests.get(i);
            int perMinute = 0;
            for (long start : requests) if (start <= last && start > last - 60_000) perMinute++;
            check(perMinute <= 60, "minute headroom");
        }
        // Server cooldown affects both reads and writes, even across independent jobs.
        long blocked = time.now;
        pacer.deferFor(65_000);
        pacer.deferFor(10_000); // must not shorten established server cooldown
        notices.clear();
        pacer.acquire(false, time, notices::add);
        check(time.now >= blocked + 65_000, "server block covers reads");
        check(notices.get(0) == 65_000 && notices.get(notices.size()-1) == 0, "countdown and resume");
        pacer.release(false);
        long after = time.now;
        pacer.acquire(false, time, notices::add);
        check(time.now == after, "reads do not spend write spacing");
        pacer.release(false);
        check(GitHubRequestPacer.retryWaitMillis(15L, false, null, 100, 0) == 15_000L, "Retry-After");
        check(GitHubRequestPacer.retryWaitMillis(null, true, 160L, 100, 0) == 61_000L, "primary reset");
        check(GitHubRequestPacer.retryWaitMillis(15L, true, 160L, 100, 0) == 61_000L, "longer server guidance");
        for (int i=0;i<5;i++) check(GitHubRequestPacer.retryWaitMillis(null, false, null, 100,i) == (60_000L << i), "exponential secondary backoff");
        check(GitHubRequestPacer.retryWaitMillis(1L, false, null, 100, 2) == 240_000L, "repeat secondary limit backoff");
        check(GitHubRequestPacer.batches(0)==0 && GitHubRequestPacer.batches(1)==1 && GitHubRequestPacer.batches(50)==1 && GitHubRequestPacer.batches(51)==2 && GitHubRequestPacer.batches(150)==3 && GitHubRequestPacer.batches(151)==4, "batch count");
        for (int i=0;i<300;i++) check(GitHubRequestPacer.batchForIndex(i)==i/50+1,"batch progress index");
        for (int total=1;total<=1000;total++) {
            int sum=0;
            for (int done=0;done<total;done+=GitHubRequestPacer.FILES_PER_BATCH) {
                int count=GitHubRequestPacer.batchFileCount(total,done);
                check(count>=1 && count<=50,"batch size"); sum+=count;
            }
            check(sum==total,"all changed files represented");
        }
        check(GitHubRequestPacer.batchFileCount(120,100)==20,"last partial batch size");
        check(GitHubRequestPacer.batchFileCount(101,100)==1,"one-file final batch");
        pacer.deferFor(70_000);
        try {
            pacer.acquire(true, delay -> { throw new InterruptedException(); }, notices::add);
            throw new AssertionError("Cancellation not honored");
        } catch (InterruptedIOException e) { check(Thread.interrupted(), "interrupt restored"); }
        // Cancellation did not leave a locked pacer.
        pacer.acquire(true, time, notices::add);
        pacer.release(true);
        pacer.deferFor(GitHubRequestPacer.MAX_AUTO_WAIT_MILLIS + 10_000);
        try {
            pacer.acquire(true, time, notices::add);
            throw new AssertionError("Extended cooldown not honored");
        } catch (IOException e) { check(e.getMessage().contains("cooldown"), "extended cooldown stopped without sending"); }
        System.out.println(checks + " GitHub request pacing and batch assertions passed");
    }
}
