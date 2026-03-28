import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.HashMap;
import java.util.List;

public class Simulation {

   public static void main(String[] args) {

      int numNodes = 100;
      double p_graph = Double.parseDouble(args[0]);
      double p_byzantine = Double.parseDouble(args[1]);
      double p_txDistribution = Double.parseDouble(args[2]);
      int numRounds = Integer.parseInt(args[3]);

      Node[] nodes = new Node[numNodes];
      for (int i = 0; i < numNodes; i++) {
         if (Math.random() < p_byzantine)
            nodes[i] = new ByzantineNode(p_graph, p_byzantine, p_txDistribution, numRounds);
         else
            nodes[i] = new TrustedNode(p_graph, p_byzantine, p_txDistribution, numRounds);
      }

      boolean[][] followees = new boolean[numNodes][numNodes];
      for (int i = 0; i < numNodes; i++) {
         for (int j = 0; j < numNodes; j++) {
            if (i == j)
               continue;
            if (Math.random() < p_graph) {
               followees[i][j] = true;
            }
         }
      }

      for (int i = 0; i < numNodes; i++)
         nodes[i].followeesSet(followees[i]);

      int numTx = 500;
      HashSet<Integer> validTxIds = new HashSet<Integer>();
      Random random = new Random();
      for (int i = 0; i < numTx; i++) {
         int r = random.nextInt();
         validTxIds.add(r);
      }

      for (int i = 0; i < numNodes; i++) {
         HashSet<Transaction> pendingTransactions = new HashSet<Transaction>();
         for (Integer txID : validTxIds) {
            if (Math.random() < p_txDistribution)
               pendingTransactions.add(new Transaction(txID));
         }
         nodes[i].pendingTransactionSet(pendingTransactions);
      }

      for (int round = 0; round < numRounds; round++) {

         HashMap<Integer, ArrayList<Integer[]>> allProposals = new HashMap<>();

         for (int i = 0; i < numNodes; i++) {
            Set<Transaction> proposals = nodes[i].followersSend();
            for (Transaction tx : proposals) {
               if (!validTxIds.contains(tx.id))
                  continue;

               for (int j = 0; j < numNodes; j++) {
                  if (!followees[j][i])
                     continue;

                  if (allProposals.containsKey(j)) {
                     Integer[] candidate = new Integer[2];
                     candidate[0] = tx.id;
                     candidate[1] = i;
                     allProposals.get(j).add(candidate);
                  } else {
                     ArrayList<Integer[]> candidates = new ArrayList<Integer[]>();
                     Integer[] candidate = new Integer[2];
                     candidate[0] = tx.id;
                     candidate[1] = i;
                     candidates.add(candidate);
                     allProposals.put(j, candidates);
                  }
               }
            }
         }

         for (int i = 0; i < numNodes; i++) {
            if (allProposals.containsKey(i))
               nodes[i].followeesReceive(allProposals.get(i));
         }
      }

      for (int i = 0; i < numNodes; i++) {
         Set<Transaction> transactions = nodes[i].followersSend();
         System.out.println("Transaction ids that Node " + i + " believes consensus on:");
         for (Transaction tx : transactions)
            System.out.println(tx.id);
         System.out.println();
      }

      System.out.println("===========================================");
      System.out.println("           CONSENSUS CHECK RESULTS        ");
      System.out.println("===========================================");

      List<Integer> trustedIndices = new ArrayList<>();
      List<Set<Transaction>> trustedOutputs = new ArrayList<>();

      for (int i = 0; i < numNodes; i++) {
         if (nodes[i] instanceof TrustedNode) {
            trustedIndices.add(i);
            trustedOutputs.add(nodes[i].followersSend());
         }
      }

      int byzantineCount = numNodes - trustedIndices.size();
      System.out.println("Total nodes      : " + numNodes);
      System.out.println("Trusted nodes    : " + trustedIndices.size());
      System.out.println("Byzantine nodes  : " + byzantineCount);
      System.out.println();

      if (trustedOutputs.isEmpty()) {
         System.out.println("No trusted nodes found!");
      } else {

         Set<Transaction> reference = trustedOutputs.get(0);
         boolean fullConsensus = true;
         int mismatchCount = 0;

         for (int i = 1; i < trustedOutputs.size(); i++) {
            if (!trustedOutputs.get(i).equals(reference)) {
               fullConsensus = false;
               mismatchCount++;
            }
         }

         if (fullConsensus) {
            System.out.println("RESULT: SUCCESS - 100% consensus achieved!");
            System.out.println("Accepted transactions: " + reference.size() + " / " + validTxIds.size());
         } else {
            System.out.println("RESULT: FAILED - Consensus not fully achieved.");
            System.out.println("Mismatched trusted nodes: " + mismatchCount + " / " + trustedOutputs.size());
            System.out.println();

            for (int i = 1; i < trustedOutputs.size(); i++) {
               Set<Transaction> current = trustedOutputs.get(i);
               if (!current.equals(reference)) {

                  Set<Transaction> missingFromCurrent = new HashSet<>(reference);
                  missingFromCurrent.removeAll(current);

                  Set<Transaction> extraInCurrent = new HashSet<>(current);
                  extraInCurrent.removeAll(reference);

                  System.out.println("  Node " + trustedIndices.get(i) + " differs from Node " + trustedIndices.get(0) + ":");
                  System.out.println("    Missing transactions : " + missingFromCurrent.size());
                  System.out.println("    Extra transactions   : " + extraInCurrent.size());
               }
            }

            Set<Transaction> commonConsensus = new HashSet<>(reference);
            for (Set<Transaction> output : trustedOutputs) {
               commonConsensus.retainAll(output);
            }
            System.out.println();
            System.out.println("Transactions agreed on by ALL trusted nodes: "
                    + commonConsensus.size() + " / " + validTxIds.size());
         }
      }

      System.out.println("===========================================");
   }
}