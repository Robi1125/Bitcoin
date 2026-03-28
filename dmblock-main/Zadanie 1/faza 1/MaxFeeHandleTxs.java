// Meno študenta:
import java.util.ArrayList;
import java.util.HashSet;

public class MaxFeeHandleTxs {

    private UTXOPool utxoPool;

    /**
     * Vytvorí verejný ledger (účtovnú knihu), ktorého aktuálny UTXOPool (zbierka nevyčerpaných
     * transakčných výstupov) je {@code utxoPool}. Vytvorí bezpečnú kópiu utxoPool.
     */
    public MaxFeeHandleTxs(UTXOPool utxoPool) {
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

            // (3) Skontroluj, či rovnaké UTXO nie je nárokované viackrát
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
     * Vypočíta transakčný poplatok (fee) pre danú transakciu.
     * Fee = súčet vstupných hodnôt - súčet výstupných hodnôt.
     * Predpokladá sa, že transakcia je platná a všetky jej vstupy sú v poole.
     */
    private double calculateFee(Transaction tx) {
        double inputSum = 0;
        double outputSum = 0;

        for (Transaction.Input input : tx.getInputs()) {
            UTXO utxo = new UTXO(input.prevTxHash, input.outputIndex);
            Transaction.Output output = utxoPool.getTxOutput(utxo);
            if (output != null)
                inputSum += output.value;
        }

        for (Transaction.Output output : tx.getOutputs()) {
            outputSum += output.value;
        }

        return inputSum - outputSum;
    }

    /**
     * Spracováva každú epochu (iteráciu) prijímaním neusporiadaného radu navrhovaných
     * transakcií a vracia množinu transakcií s maximálnymi celkovými poplatkami.
     *
     * Heuristika: v každom prechode vyberieme platnú transakciu s najvyšším poplatkom
     * (greedy podľa fee), prijmeme ju, aktualizujeme pool a opakujeme,
     * kým existuje aspoň jedna platná transakcia.
     */
    public Transaction[] handler(Transaction[] possibleTxs) {
        ArrayList<Transaction> validTxs = new ArrayList<>();
        boolean[] accepted = new boolean[possibleTxs.length];

        boolean found = true;
        while (found) {
            found = false;

            // Nájdi platnú transakciu s najvyšším poplatkom v tomto prechode
            int bestIndex = -1;
            double bestFee = -1;

            for (int i = 0; i < possibleTxs.length; i++) {
                if (accepted[i])
                    continue;

                Transaction tx = possibleTxs[i];
                if (txIsValid(tx)) {
                    double fee = calculateFee(tx);
                    if (fee > bestFee) {
                        bestFee = fee;
                        bestIndex = i;
                    }
                }
            }

            // Ak sme našli najlepšiu transakciu, prijmi ju
            if (bestIndex != -1) {
                found = true;
                accepted[bestIndex] = true;
                Transaction tx = possibleTxs[bestIndex];
                validTxs.add(tx);

                // Odstráň spotrebované UTXO z poolu
                for (Transaction.Input input : tx.getInputs()) {
                    UTXO utxo = new UTXO(input.prevTxHash, input.outputIndex);
                    utxoPool.removeUTXO(utxo);
                }

                // Pridaj nové UTXO vytvorené touto transakciou do poolu
                byte[] txHash = tx.getHash();
                ArrayList<Transaction.Output> outputs = tx.getOutputs();
                for (int j = 0; j < outputs.size(); j++) {
                    UTXO utxo = new UTXO(txHash, j);
                    utxoPool.addUTXO(utxo, outputs.get(j));
                }
            }
        }

        return validTxs.toArray(new Transaction[0]);
    }
}
