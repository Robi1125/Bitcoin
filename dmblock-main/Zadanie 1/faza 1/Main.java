public class Main {
    public static void main(String[] args) {

        // === KEY PAIRS ===
        byte[] seed = new byte[32];
        PRGen rand = new PRGen(seed);
        RSAKeyPair Alice = new RSAKeyPair(rand, 512);
        RSAKeyPair Bob   = new RSAKeyPair(rand, 512);
        RSAKeyPair Carol = new RSAKeyPair(rand, 512);
        RSAKeyPair Eve   = new RSAKeyPair(rand, 512);

        RSAKey AlicePUB = Alice.getPublicKey();
        RSAKey BobPUB   = Bob.getPublicKey();
        RSAKey CarolPUB = Carol.getPublicKey();
        RSAKey EvePUB   = Eve.getPublicKey();

        RSAKey AlicePRIV = Alice.getPrivateKey();
        RSAKey BobPRIV   = Bob.getPrivateKey();
        RSAKey EvePRIV   = Eve.getPrivateKey();

        // === GENESIS TRANSACTION ===
        System.out.println("=== GENESIS TRANSACTION ===");
        Transaction genesis = new Transaction();
        genesis.addOutput(10, AlicePUB);  // Alice gets 10 BTC
        genesis.addOutput(6, BobPUB);     // Bob gets 6 BTC
        genesis.finalize();
        System.out.println("Alice initial balance: 10 BTC");
        System.out.println("Bob initial balance: 6 BTC");

        // === POOL INITIALIZATION ===
        System.out.println("\n=== POOL INITIALIZATION ===");
        UTXOPool pool = new UTXOPool();
        pool.addUTXO(new UTXO(genesis.getHash(), 0), genesis.getOutput(0));
        pool.addUTXO(new UTXO(genesis.getHash(), 1), genesis.getOutput(1));
        System.out.println("Pool initialized with 2 UTXOs");

        HandleTxs handleTxs = new HandleTxs(pool);

        // === CREATE TRANSACTIONS ===
        System.out.println("\n=== CREATING TRANSACTIONS ===");

        // TxA: Alice sends 7 BTC to Bob, 2 BTC back to herself (1 BTC fee)
        System.out.println("TxA: Alice sends 7 BTC to Bob, 2 BTC back to herself (1 BTC fee)");
        Transaction txA = new Transaction();
        txA.addInput(genesis.getHash(), 0);
        txA.addOutput(7.0, BobPUB);
        txA.addOutput(2.0, AlicePUB);
        txA.finalize();
        txA.addSignature(AlicePRIV.sign(txA.getDataToSign(0)), 0);
        txA.finalize();

        // TxB: Bob spends the 7 BTC he got from TxA (depends on TxA!)
        System.out.println("TxB: Bob sends 6 BTC to Carol (depends on TxA!)");
        Transaction txB = new Transaction();
        txB.addInput(txA.getHash(), 0);
        txB.addOutput(6.0, CarolPUB);
        txB.finalize();
        txB.addSignature(BobPRIV.sign(txB.getDataToSign(0)), 0);
        txB.finalize();

        // TxC: Bob spends his original 6 BTC from genesis (1 BTC fee)
        System.out.println("TxC: Bob sends 5 BTC to Carol from genesis (1 BTC fee)");
        Transaction txC = new Transaction();
        txC.addInput(genesis.getHash(), 1);
        txC.addOutput(5.0, CarolPUB);
        txC.finalize();
        txC.addSignature(BobPRIV.sign(txC.getDataToSign(0)), 0);
        txC.finalize();

        // TxD: Eve tries to spend Alice's UTXO (invalid - wrong signature!)
        System.out.println("TxD: Eve tries to spend Alice's UTXO (invalid - wrong signature!)");
        Transaction txD = new Transaction();
        txD.addInput(genesis.getHash(), 0);
        txD.addOutput(10.0, EvePUB);
        txD.finalize();
        txD.addSignature(EvePRIV.sign(txD.getDataToSign(0)), 0);  // Eve signs instead of Alice!
        txD.finalize();

        // === HANDLER ===
        System.out.println("\n=== PROCESSING TRANSACTIONS ===");
        System.out.println("Order sent to handler: [TxB, TxD, TxC, TxA]");
        System.out.println("(TxB depends on TxA - intentionally wrong order!)");
        Transaction[] possibleTxs = {txB, txD, txC, txA};
        Transaction[] result = handleTxs.handler(possibleTxs);

        // === RESULTS ===
        System.out.println("\n=== FINAL RESULTS ===");
        System.out.println("Accepted transactions: " + result.length + " out of " + possibleTxs.length);
        System.out.println("\nFinal UTXO pool:");
        for (UTXO utxo : handleTxs.UTXOPoolGet().getAllUTXO()) {
            Transaction.Output out = handleTxs.UTXOPoolGet().getTxOutput(utxo);
            System.out.println("  " + out.value + " BTC");
        }
    }
}
