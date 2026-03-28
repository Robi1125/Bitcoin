// Meno študenta:
import java.util.ArrayList;
import java.util.HashSet;

public class HandleTxs {

    private UTXOPool utxoPool;

    /**
     * Vytvorí verejný ledger (účtovnú knihu), ktorého aktuálny UTXOPool (zbierka nevyčerpaných
     * transakčných výstupov) je {@code utxoPool}. Malo by to vytvoriť bezpečnú kópiu
     * utxoPool pomocou konštruktora UTXOPool (UTXOPool uPool).
     */
    public HandleTxs(UTXOPool utxoPool) {
        this.utxoPool = new UTXOPool(utxoPool);
    }

    /**
     * @return aktuálny UTXO pool.
     * Ak nenájde žiadny aktuálny UTXO pool, tak vráti prázdny (nie nulový) objekt {@code UTXOPool}.
     */
    public UTXOPool UTXOPoolGet() {
        if (utxoPool != null)
            return utxoPool;
        return new UTXOPool();
    }

    /**
     * @return true, ak
     * (1) sú všetky nárokované výstupy {@code tx} v aktuálnom UTXO pool,
     * (2) podpisy na každom vstupe {@code tx} sú platné,
     * (3) žiadne UTXO nie je nárokované viackrát,
     * (4) všetky výstupné hodnoty {@code tx} sú nezáporné a
     * (5) súčet vstupných hodnôt {@code tx} je väčší alebo rovný súčtu jej
     *     výstupných hodnôt; a false inak.
     */
    public boolean txIsValid(Transaction tx) {
        double inputSum = 0;
        double outputSum = 0;
        HashSet<UTXO> claimedUTXOs = new HashSet<>();

        ArrayList<Transaction.Input> inputs = tx.getInputs();

        for (int i = 0; i < inputs.size(); i++) {
            Transaction.Input input = inputs.get(i);

            // (1) Skontroluj, či je nárokované UTXO v poole
            UTXO utxo = new UTXO(input.prevTxHash, input.outputIndex);
            if (!utxoPool.contains(utxo))
                return false;

            // (2) Skontroluj platnosť podpisu
            Transaction.Output claimedOutput = utxoPool.getTxOutput(utxo);
            byte[] dataToSign = tx.getDataToSign(i);
            if (!claimedOutput.address.verifySignature(dataToSign, input.signature))
                return false;

            // (3) Skontroluj, či rovnaké UTXO nie je nárokované viackrát v tejto transakcii
            if (!claimedUTXOs.add(utxo))
                return false;

            inputSum += claimedOutput.value;
        }

        // (4) Skontroluj, či sú všetky výstupné hodnoty nezáporné
        for (Transaction.Output output : tx.getOutputs()) {
            if (output.value < 0)
                return false;
            outputSum += output.value;
        }

        // (5) Skontroluj, či súčet vstupov >= súčet výstupov
        return inputSum >= outputSum;
    }

    /**
     * Spracováva každú epochu (iteráciu) prijímaním neusporiadaného radu navrhovaných
     * transakcií, kontroluje správnosť každej transakcie, vracia pole vzájomne
     * platných prijatých transakcií a aktualizuje aktuálny UTXO pool podľa potreby.
     *
     * Vrátená množina je maximálna v tom zmysle, že žiadnu ďalšiu transakciu
     * zo vstupu nie je možné pridať a zachovať vzájomnú platnosť.
     */
    public Transaction[] handler(Transaction[] possibleTxs) {
        ArrayList<Transaction> validTxs = new ArrayList<>();
        boolean found = true;
        boolean[] accepted = new boolean[possibleTxs.length];

        int round = 1;
        while (found) {
            found = false;
            System.out.println("\n=== ROUND " + round + " ===");

            for (int i = 0; i < possibleTxs.length; i++) {
                if (accepted[i]) {
                    System.out.println("  Tx[" + i + "] → already accepted, skipping");
                    continue;
                }

                Transaction tx = possibleTxs[i];
                if (txIsValid(tx)) {
                    accepted[i] = true;
                    found = true;
                    validTxs.add(tx);
                    System.out.println("  Tx[" + i + "] → VALID, accepted ✓");

                    for (Transaction.Input input : tx.getInputs()) {
                        UTXO utxo = new UTXO(input.prevTxHash, input.outputIndex);
                        utxoPool.removeUTXO(utxo);
                        System.out.println("    UTXO removed from pool");
                    }

                    byte[] txHash = tx.getHash();
                    ArrayList<Transaction.Output> outputs = tx.getOutputs();
                    for (int j = 0; j < outputs.size(); j++) {
                        UTXO utxo = new UTXO(txHash, j);
                        utxoPool.addUTXO(utxo, outputs.get(j));
                        System.out.println("    New UTXO added: " + outputs.get(j).value + " BTC");
                    }
                } else {
                    System.out.println("  Tx[" + i + "] → INVALID, rejected ✗");
                }
            }
            round++;
        }

        System.out.println("\n=== PROCESSING COMPLETE ===");
        System.out.println("Accepted transactions: " + validTxs.size());
        return validTxs.toArray(new Transaction[0]);
    }
}