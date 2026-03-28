import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class TrustedNode implements Node {

    private final int numRounds;
    private int currentRound;

    private boolean[] followees;
    private int numFollowees;

    private Set<Transaction> pendingTransactions;
    private Set<Integer> activeFollowees;
    
    public TrustedNode(double p_graph, double p_byzantine, double p_txDistribution, int numRounds) {
        this.numRounds = numRounds;
        this.currentRound = 0;
        this.pendingTransactions = new HashSet<>();
        this.activeFollowees = new HashSet<>();
    }

    @Override
    public void followeesSet(boolean[] followees) {
        this.followees = followees;
        this.numFollowees = 0;
        for (boolean f : followees) {
            if (f) numFollowees++;
        }
    }

    @Override
    public void pendingTransactionSet(Set<Transaction> pendingTransactions) {
        this.pendingTransactions = new HashSet<>(pendingTransactions);
    }

    @Override
    public Set<Transaction> followersSend() {
        return new HashSet<>(pendingTransactions);
    }

    @Override
    public void followeesReceive(ArrayList<Integer[]> candidates) {
        currentRound++;

        Map<Integer, Integer> roundVotes = new HashMap<>();
        for (Integer[] candidate : candidates) {
            int txId   = candidate[0];
            int sender = candidate[1];
            if (sender >= 0 && sender < followees.length && followees[sender]) {
                activeFollowees.add(sender);
                roundVotes.merge(txId, 1, Integer::sum);
            }
        }

        int effectiveCount = activeFollowees.isEmpty()
                ? Math.max(numFollowees, 1)
                : activeFollowees.size();

        double progress = (double) currentRound / numRounds;

        if (progress <= 0.3) {
            for (Integer txId : roundVotes.keySet()) {
                pendingTransactions.add(new Transaction(txId));
            }
            return;
        }

        final double threshold = 0.5;

        for (Map.Entry<Integer, Integer> entry : roundVotes.entrySet()) {
            int txId  = entry.getKey();
            int votes = entry.getValue();
            if ((double) votes / effectiveCount >= threshold) {
                pendingTransactions.add(new Transaction(txId));
            }
        }
        boolean isLastRound = (currentRound == numRounds);

        int totalVotesThisRound = roundVotes.values().stream()
                .mapToInt(Integer::intValue).sum();
        boolean enoughData = totalVotesThisRound >= Math.max(1, effectiveCount / 2);

        if (isLastRound || enoughData) {
            pendingTransactions.removeIf(tx -> {
                int votes = roundVotes.getOrDefault(tx.id, 0);
                return (double) votes / effectiveCount < threshold;
            });
        }
    }
}