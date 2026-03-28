import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MaxFeeHandleTxsTest {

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

    private Transaction createGenesisTx(double value, RSAKey recipient) {
        Transaction tx = new Transaction();
        tx.addOutput(value, recipient);
        tx.finalize();
        utxoPool.addUTXO(new UTXO(tx.getHash(), 0), tx.getOutput(0));
        return tx;
    }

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
    // MaxFeeHandleTxs tests
    // -------------------------------------------------------------------------

    @Test
    public void test1_handler_withSimpleValidTransactions() {
        // Arrange
        Transaction g1 = createGenesisTx(10.0, kp0.getPublicKey());
        Transaction g2 = createGenesisTx(20.0, kp1.getPublicKey());
        MaxFeeHandleTxs handler = new MaxFeeHandleTxs(utxoPool);

        Transaction tx1 = createTx(g1, 0, kp0, 9.0, kp2.getPublicKey());  // fee = 1.0
        Transaction tx2 = createTx(g2, 0, kp1, 18.0, kp3.getPublicKey()); // fee = 2.0

        // Act
        Transaction[] result = handler.handler(new Transaction[]{tx1, tx2});

        // Assert
        assertEquals(2, result.length, "Obe platné transakcie musia byť prijaté");
    }

    @Test
    public void test2_handler_whenTwoTransactionsClaimSameOutput() {
        // Arrange
        Transaction genesis = createGenesisTx(10.0, kp0.getPublicKey());
        MaxFeeHandleTxs handler = new MaxFeeHandleTxs(utxoPool);

        Transaction tx1 = createTx(genesis, 0, kp0, 9.0, kp1.getPublicKey()); // fee = 1.0
        Transaction tx2 = createTx(genesis, 0, kp0, 5.0, kp2.getPublicKey()); // fee = 5.0

        // Act
        Transaction[] result = handler.handler(new Transaction[]{tx1, tx2});

        // Assert
        assertEquals(1, result.length, "Iba jedna transakcia musí byť prijatá (double spend)");
        assertEquals(5.0, result[0].getOutput(0).value, 0.001,
                "Transakcia s vyšším fee (output=5.0, fee=5.0) musí byť vybraná");
    }

    @Test
    public void test3_handler_withComplexMixOfValidAndInvalidTransactions() {
        // Arrange
        Transaction g1 = createGenesisTx(10.0, kp0.getPublicKey());
        Transaction g2 = createGenesisTx(20.0, kp1.getPublicKey());
        Transaction g3 = createGenesisTx(30.0, kp2.getPublicKey());
        MaxFeeHandleTxs handler = new MaxFeeHandleTxs(utxoPool);

        Transaction tx1 = createTx(g1, 0, kp0, 8.0, kp3.getPublicKey());  // valid, fee = 2.0
        Transaction tx2 = createTx(g2, 0, kp1, 15.0, kp3.getPublicKey()); // valid, fee = 5.0
        Transaction tx3 = createTx(g3, 0, kp2, 25.0, kp4.getPublicKey()); // valid, fee = 5.0

        // Invalid — wrong private key
        Transaction tx4 = new Transaction();
        tx4.addInput(g1.getHash(), 0);
        tx4.addOutput(9.0, kp4.getPublicKey());
        tx4.addSignature(kp1.getPrivateKey().sign(tx4.getDataToSign(0)), 0); // wrong key
        tx4.finalize();

        // Invalid — output > input
        Transaction tx5 = new Transaction();
        tx5.addInput(g2.getHash(), 0);
        tx5.addOutput(50.0, kp4.getPublicKey());
        tx5.addSignature(kp1.getPrivateKey().sign(tx5.getDataToSign(0)), 0);
        tx5.finalize();

        // Act
        Transaction[] result = handler.handler(new Transaction[]{tx1, tx2, tx3, tx4, tx5});

        // Assert
        assertEquals(3, result.length, "Iba 3 platné transakcie musia byť prijaté");

        // Verify total fee = sum of (output values subtracted from input values)
        // tx1: 10.0 - 8.0 = 2.0, tx2: 20.0 - 15.0 = 5.0, tx3: 30.0 - 25.0 = 5.0 => total = 12.0
        double totalFee = 0;
        for (Transaction tx : result) {
            double outputVal = 0;
            for (Transaction.Output out : tx.getOutputs()) outputVal += out.value;
            // fee = sum of inputs - sum of outputs
            // We know each result tx has exactly one input from a genesis tx
            // so input value = genesis output value, which we stored in the pool
            double inputVal = 0;
            for (Transaction.Input in : tx.getInputs()) {
                UTXO utxo = new UTXO(in.prevTxHash, in.outputIndex);
                // Rebuild original pool to look up genesis values
                if (java.util.Arrays.equals(in.prevTxHash, g1.getHash())) inputVal += 10.0;
                else if (java.util.Arrays.equals(in.prevTxHash, g2.getHash())) inputVal += 20.0;
                else if (java.util.Arrays.equals(in.prevTxHash, g3.getHash())) inputVal += 30.0;
            }
            totalFee += (inputVal - outputVal);
        }
        assertEquals(12.0, totalFee, 0.001, "Celkový poplatok musí byť 12.0 (2.0 + 5.0 + 5.0)");
    }
}
