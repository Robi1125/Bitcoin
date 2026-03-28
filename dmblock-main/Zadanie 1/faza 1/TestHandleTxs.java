import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TestHandleTxs{

    // Shared test fixtures
    private UTXOPool utxoPool;
    private RSAKeyPair kp0, kp1, kp2, kp3, kp4;

    @BeforeEach
    public void setUp() {
        utxoPool = new UTXOPool();
        PRGen prgen = new PRGen(new byte[32]);
        kp0 = new RSAKeyPair(prgen, 512);
        kp1 = new RSAKeyPair(prgen, 512);
        kp2 = new RSAKeyPair(prgen, 512);
        kp3 = new RSAKeyPair(prgen, 512);
        kp4 = new RSAKeyPair(prgen, 512);
    }

    // -------------------------------------------------------------------------
    // Helper methods
    // -------------------------------------------------------------------------

    /**
     * Creates a genesis transaction (no inputs) with one output,
     * and adds it to the utxoPool.
     */
    private Transaction createGenesisTx(double value, RSAKey recipient) {
        Transaction tx = new Transaction();
        tx.addOutput(value, recipient);
        tx.finalize();
        utxoPool.addUTXO(new UTXO(tx.getHash(), 0), tx.getOutput(0));
        return tx;
    }

    /**
     * Creates a valid signed transaction spending one output and producing one output.
     */
    private Transaction createTx(Transaction prevTx, int outIndex,
                                 RSAKeyPair senderKp, double value, RSAKey recipient) {
        Transaction tx = new Transaction();
        tx.addInput(prevTx.getHash(), outIndex);
        tx.addOutput(value, recipient);
        byte[] sig = senderKp.getPrivateKey().sign(tx.getDataToSign(0));
        tx.addSignature(sig, 0);
        tx.finalize();
        return tx;
    }

    // -------------------------------------------------------------------------
    // txIsValid() tests
    // -------------------------------------------------------------------------

    @Test
    public void test1_txIsValid_withValidTransaction() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);
        Transaction tx = createTx(genesis, 0, kp0, 9.0, kp1.getPublicKey());

        // Act
        boolean result = handler.txIsValid(tx);

        // Assert
        assertTrue(result, "Platná transakcia musí byť validná");
    }

    @Test
    public void test2_txIsValid_withSignatureOverIncorrectData() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx = new Transaction();
        tx.addInput(genesis.getHash(), 0);
        tx.addOutput(9.0, kp1.getPublicKey());
        // Sign incorrect data instead of tx.getDataToSign(0)
        byte[] wrongSig = kp0.getPrivateKey().sign(new byte[]{1, 2, 3, 4, 5});
        tx.addSignature(wrongSig, 0);
        tx.finalize();

        // Act
        boolean result = handler.txIsValid(tx);

        // Assert
        assertFalse(result, "Transakcia s podpisom nekorektných dát musí byť neplatná");
    }

    @Test
    public void test3_txIsValid_withSignatureFromWrongPrivateKey() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx = new Transaction();
        tx.addInput(genesis.getHash(), 0);
        tx.addOutput(9.0, kp1.getPublicKey());
        // Sign with kp1's private key instead of kp0's
        byte[] wrongSig = kp1.getPrivateKey().sign(tx.getDataToSign(0));
        tx.addSignature(wrongSig, 0);
        tx.finalize();

        // Act
        boolean result = handler.txIsValid(tx);

        // Assert
        assertFalse(result, "Transakcia podpísaná neplatným privátnym kľúčom musí byť neplatná");
    }

    @Test
    public void test4_txIsValid_whenOutputExceedsInput() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx = new Transaction();
        tx.addInput(genesis.getHash(), 0);
        tx.addOutput(15.0, kp1.getPublicKey()); // 15 > 10
        byte[] sig = kp0.getPrivateKey().sign(tx.getDataToSign(0));
        tx.addSignature(sig, 0);
        tx.finalize();

        // Act
        boolean result = handler.txIsValid(tx);

        // Assert
        assertFalse(result, "Transakcia kde output > input musí byť neplatná");
    }

    @Test
    public void test5_txIsValid_whenOutputNotInUTXOPool() {
        // Arrange
        // Empty pool — no genesis tx added
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx = new Transaction();
        tx.addInput(new byte[32], 0); // non-existent hash
        tx.addOutput(5.0, kp1.getPublicKey());
        byte[] sig = kp0.getPrivateKey().sign(tx.getDataToSign(0));
        tx.addSignature(sig, 0);
        tx.finalize();

        // Act
        boolean result = handler.txIsValid(tx);

        // Assert
        assertFalse(result, "Transakcia nárokujúca UTXO mimo poolu musí byť neplatná");
    }

    @Test
    public void test6_txIsValid_whenSameUTXOClaimedTwice() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx = new Transaction();
        tx.addInput(genesis.getHash(), 0);
        tx.addInput(genesis.getHash(), 0); // same UTXO twice
        tx.addOutput(9.0, kp1.getPublicKey());
        byte[] sig0 = kp0.getPrivateKey().sign(tx.getDataToSign(0));
        byte[] sig1 = kp0.getPrivateKey().sign(tx.getDataToSign(1));
        tx.addSignature(sig0, 0);
        tx.addSignature(sig1, 1);
        tx.finalize();

        // Act
        boolean result = handler.txIsValid(tx);

        // Assert
        assertFalse(result, "Transakcia nárokujúca rovnaký UTXO viackrát musí byť neplatná");
    }

    @Test
    public void test7_txIsValid_whenOutputValueIsNegative() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx = new Transaction();
        tx.addInput(genesis.getHash(), 0);
        tx.addOutput(-1.0, kp1.getPublicKey()); // negative output
        byte[] sig = kp0.getPrivateKey().sign(tx.getDataToSign(0));
        tx.addSignature(sig, 0);
        tx.finalize();

        // Act
        boolean result = handler.txIsValid(tx);

        // Assert
        assertFalse(result, "Transakcia so zápornou output hodnotou musí byť neplatná");
    }

    // -------------------------------------------------------------------------
    // handler() tests
    // -------------------------------------------------------------------------

    @Test
    public void test8_handler_withSimpleValidTransactions() {
        // Arrange
        Transaction g1 = createGenesisTx(10.0, kp0.getPublicKey());
        Transaction g2 = createGenesisTx(20.0, kp1.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx1 = createTx(g1, 0, kp0, 9.0, kp2.getPublicKey());
        Transaction tx2 = createTx(g2, 0, kp1, 18.0, kp3.getPublicKey());

        // Act
        Transaction[] result = handler.handler(new Transaction[]{tx1, tx2});

        // Assert
        assertEquals(2, result.length, "Obe platné transakcie musia byť prijaté");
    }

    @Test
    public void test9_handler_withSomeInvalidDueToWrongSignature() {
        // Arrange
        Transaction g1 = createGenesisTx(10.0, kp0.getPublicKey());
        Transaction g2 = createGenesisTx(10.0, kp1.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx1 = createTx(g1, 0, kp0, 9.0, kp2.getPublicKey()); // valid

        Transaction tx2 = new Transaction(); // invalid — wrong signature
        tx2.addInput(g2.getHash(), 0);
        tx2.addOutput(9.0, kp3.getPublicKey());
        tx2.addSignature(kp0.getPrivateKey().sign(tx2.getDataToSign(0)), 0); // wrong key
        tx2.finalize();

        // Act
        Transaction[] result = handler.handler(new Transaction[]{tx1, tx2});

        // Assert
        assertEquals(1, result.length, "Iba platná transakcia musí byť prijatá");
        assertEquals(tx1.getHash(), result[0].getHash(), "Prijatá musí byť tx1");
    }

    @Test
    public void test10_handler_withSomeInvalidDueToInputLessThanOutput() {
        // Arrange
        Transaction g1 = createGenesisTx(10.0, kp0.getPublicKey());
        Transaction g2 = createGenesisTx(10.0, kp1.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx1 = createTx(g1, 0, kp0, 9.0, kp2.getPublicKey()); // valid

        Transaction tx2 = new Transaction(); // invalid — output > input
        tx2.addInput(g2.getHash(), 0);
        tx2.addOutput(20.0, kp3.getPublicKey());
        tx2.addSignature(kp1.getPrivateKey().sign(tx2.getDataToSign(0)), 0);
        tx2.finalize();

        // Act
        Transaction[] result = handler.handler(new Transaction[]{tx1, tx2});

        // Assert
        assertEquals(1, result.length, "Iba platná transakcia musí byť prijatá");
    }

    @Test
    public void test11_handler_withDoubleSpends() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        // Both spend the same output
        Transaction tx1 = createTx(genesis, 0, kp0, 9.0, kp1.getPublicKey());
        Transaction tx2 = createTx(genesis, 0, kp0, 8.0, kp2.getPublicKey());

        // Act
        Transaction[] result = handler.handler(new Transaction[]{tx1, tx2});

        // Assert
        assertEquals(1, result.length, "Iba jedna z double spend transakcií musí byť prijatá");
    }

    @Test
    public void test12_handler_withTransactionsDependingOnOthersInSameBlock() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx1 = createTx(genesis, 0, kp0, 9.0, kp1.getPublicKey());
        Transaction tx2 = createTx(tx1, 0, kp1, 8.0, kp2.getPublicKey()); // depends on tx1

        // Submit in reverse order to test dependency resolution
        Transaction[] result = handler.handler(new Transaction[]{tx2, tx1});

        // Assert
        assertEquals(2, result.length, "Obe závislé transakcie musia byť prijaté");
    }

    @Test
    public void test13_handler_withSomeTakingInputFromNonExistentUTXO() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx1 = createTx(genesis, 0, kp0, 9.0, kp1.getPublicKey()); // valid

        Transaction tx2 = new Transaction(); // invalid — non-existent UTXO
        tx2.addInput(new byte[32], 0);
        tx2.addOutput(5.0, kp2.getPublicKey());
        tx2.addSignature(kp0.getPrivateKey().sign(tx2.getDataToSign(0)), 0);
        tx2.finalize();

        // Act
        Transaction[] result = handler.handler(new Transaction[]{tx1, tx2});

        // Assert
        assertEquals(1, result.length, "Iba transakcia s existujúcim UTXO musí byť prijatá");
    }

    @Test
    public void test14_handler_withComplexTransactions() {
        // Arrange
        Transaction g1 = createGenesisTx(10.0, kp0.getPublicKey());
        Transaction g2 = createGenesisTx(20.0, kp1.getPublicKey());
        Transaction g3 = createGenesisTx(30.0, kp2.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx1 = createTx(g1, 0, kp0, 9.0, kp3.getPublicKey());
        Transaction tx2 = createTx(g2, 0, kp1, 18.0, kp3.getPublicKey());
        Transaction tx3 = createTx(g3, 0, kp2, 25.0, kp4.getPublicKey());
        Transaction tx4 = createTx(tx1, 0, kp3, 8.0, kp4.getPublicKey()); // depends on tx1

        // Act — submitted in mixed order
        Transaction[] result = handler.handler(new Transaction[]{tx4, tx2, tx3, tx1});

        // Assert
        assertEquals(4, result.length, "Všetky 4 platné transakcie musia byť prijaté");
    }

    @Test
    public void test15_handler_verifyPoolUpdatedAfterCall() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        HandleTxs handler = new HandleTxs(utxoPool);

        Transaction tx1 = createTx(genesis, 0, kp0, 9.0, kp1.getPublicKey());

        // Act — first call
        handler.handler(new Transaction[]{tx1});

        // tx2 spends the output of tx1 — only valid if pool was updated
        Transaction tx2 = createTx(tx1, 0, kp1, 8.0, kp2.getPublicKey());
        Transaction[] result = handler.handler(new Transaction[]{tx2});

        // Assert
        assertEquals(1, result.length, "tx2 musí byť prijatá po aktualizácii poolu");

        UTXO spentUTXO = new UTXO(genesis.getHash(), 0);
        assertFalse(handler.UTXOPoolGet().contains(spentUTXO),
                "Minutý UTXO genesis nesmie byť v poole");

        UTXO newUTXO = new UTXO(tx1.getHash(), 0);
        assertFalse(handler.UTXOPoolGet().contains(newUTXO),
                "Minutý UTXO tx1 nesmie byť v poole");
    }
}