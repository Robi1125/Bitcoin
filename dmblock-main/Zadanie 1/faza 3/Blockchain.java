// Meno študenta:
// Blockchain by mal na naplnenie funkcií udržiavať iba obmedzené množstvo uzlov
// Nemali by ste mať všetky bloky pridané do blockchainu v pamäti
// pretože by to mohlo spôsobiť pretečenie pamäte.
import java.util.ArrayList;
import java.util.HashMap;

public class Blockchain {
    public static final int CUT_OFF_AGE = 12;

    // všetky potrebné informácie na spracovanie bloku v reťazi blokov
    private class BlockNode {
        public Block b;
        public BlockNode parent;
        public ArrayList<BlockNode> children;
        public int height;
        // utxo pool na vytvorenie nového bloku na vrchu tohto bloku
        private UTXOPool uPool;

        public BlockNode(Block b, BlockNode parent, UTXOPool uPool) {
            this.b = b;
            this.parent = parent;
            children = new ArrayList<BlockNode>();
            this.uPool = uPool;
            if (parent != null) {
                height = parent.height + 1;
                parent.children.add(this);
            } else {
                height = 1;
            }
        }

        public UTXOPool getUTXOPoolCopy() {
            return new UTXOPool(uPool);
        }
    }

    /** Mapa: hash bloku -> BlockNode pre O(1) vyhľadávanie rodiča */
    private HashMap<ByteArrayWrapper, BlockNode> blockMap;

    /** Uzol s aktuálnou maximálnou výškou (pri rovnakej výške najstarší) */
    private BlockNode maxHeightNode;

    /** Globálny pool transakcií pre celý blockchain */
    private TransactionPool txPool;

    /**
     * Vytvor prázdny blockchain iba s prvým (Genesis) blokom. Predpokladajme, že
     * {@code genesisBlock} je platný blok
     */
    public Blockchain(Block genesisBlock) {
        blockMap = new HashMap<>();
        txPool = new TransactionPool();

        // Zostav počiatočný UTXO pool z coinbase transakcie genesis bloku
            UTXOPool genesisUTXOPool = new UTXOPool();
        Transaction coinbase = genesisBlock.getCoinbase();
        for (int i = 0; i < coinbase.numOutputs(); i++) {
            UTXO utxo = new UTXO(coinbase.getHash(), i);
            genesisUTXOPool.addUTXO(utxo, coinbase.getOutput(i));
        }

        // Vytvor koreňový uzol (height = 1, parent = null)
        BlockNode genesisNode = new BlockNode(genesisBlock, null, genesisUTXOPool);
        blockMap.put(new ByteArrayWrapper(genesisBlock.getHash()), genesisNode);
        maxHeightNode = genesisNode;
    }

    /** Získaj najvyšší (maximum height) blok */
    public Block getBlockAtMaxHeight() {
        return maxHeightNode.b;
    }

    /**
     * Získaj UTXOPool na ťaženie nového bloku na vrchu najvyššieho (max height)
     * bloku
     */
    public UTXOPool getUTXOPoolAtMaxHeight() {
        return maxHeightNode.getUTXOPoolCopy();
    }

    /** Získaj pool transakcií na vyťaženie nového bloku */
    public TransactionPool getTransactionPool() {
        return txPool;
    }

    /**
     * Pridaj {@code block} do blockchainu, ak je platný. Kvôli platnosti by mali
     * byť všetky transakcie platné a blok by mal byť na
     * {@code height > (maxHeight - CUT_OFF_AGE)}.
     *
     * Môžete napríklad vyskúšať vytvoriť nový blok nad blokom Genesis (výška bloku
     * 2), ak height blockchainu je {@code <=
     * CUT_OFF_AGE + 1}. Len čo {@code height > CUT_OFF_AGE + 1}, nemôžete vytvoriť
     * nový blok vo výške 2.
     *
     * @return true, ak je blok úspešne pridaný
     */
    public boolean blockAdd(Block block) {
        // Genesis blok (prevHash == null) sa nepridáva cez blockAdd
        byte[] prevHash = block.getPrevBlockHash();
        if (prevHash == null) {
            return false;
        }

        // Nájdi rodičovský uzol podľa hash predchádzajúceho bloku
        BlockNode parentNode = blockMap.get(new ByteArrayWrapper(prevHash));
        if (parentNode == null) {
            return false;
        }

        // Skontroluj, či je výška nového bloku v povolenom rozsahu
        int newHeight = parentNode.height + 1;
        if (newHeight <= maxHeightNode.height - CUT_OFF_AGE) {
            return false;
        }

        // Overenie transakcií voči UTXO poolu rodiča (kópia, aby sme nepoškodili originál)
        UTXOPool parentPoolCopy = parentNode.getUTXOPoolCopy();
        HandleTxs handleTxs = new HandleTxs(parentPoolCopy);

        Transaction[] blockTxs = block.getTransactions().toArray(new Transaction[0]);
        Transaction[] validTxs = handleTxs.handler(blockTxs);

        // Nový UTXO pool = stav po spracovaní platných transakcií
        UTXOPool newPool = handleTxs.UTXOPoolGet();

        // Coinbase transakcia bloku je dostupná pre nasledujúci blok — pridaj ju teraz
        Transaction coinbase = block.getCoinbase();
        for (int i = 0; i < coinbase.numOutputs(); i++) {
            UTXO utxo = new UTXO(coinbase.getHash(), i);
            newPool.addUTXO(utxo, coinbase.getOutput(i));
        }

        // Vytvor nový uzol a zaregistruj ho v mape
        BlockNode newNode = new BlockNode(block, parentNode, newPool);
        blockMap.put(new ByteArrayWrapper(block.getHash()), newNode);

        // Aktualizuj maxHeightNode len ak je nový blok VYŠŠÍ (pri rovnakej výške
        // ponecháme pôvodný — t.j. najstarší blok vyhráva remízu)
        if (newHeight > maxHeightNode.height) {
            maxHeightNode = newNode;
        }

        // Odstráň platné transakcie bloku z globálneho transakčného poolu
        for (Transaction tx : validTxs) {
            txPool.removeTransaction(tx.getHash());
        }

        // Vyčisti bloky, ktoré sú príliš staré na to, aby sa nad nimi dal postaviť nový blok
        pruneOldBlocks();

        return true;
    }

    /** Pridaj transakciu do transakčného poolu */
    public void transactionAdd(Transaction tx) {
        txPool.addTransaction(tx);
    }

    /**
     * Odstráni z pamäte bloky s výškou <= maxHeight - CUT_OFF_AGE.
     * Tieto bloky už nikdy nemôžu byť rodičom platného nového bloku.
     */
    private void pruneOldBlocks() {
        int cutoff = maxHeightNode.height - CUT_OFF_AGE;
        ArrayList<ByteArrayWrapper> toRemove = new ArrayList<>();
        for (HashMap.Entry<ByteArrayWrapper, BlockNode> entry : blockMap.entrySet()) {
            if (entry.getValue().height <= cutoff) {
                toRemove.add(entry.getKey());
            }
        }
        for (ByteArrayWrapper key : toRemove) {
            blockMap.remove(key);
        }
    }
}