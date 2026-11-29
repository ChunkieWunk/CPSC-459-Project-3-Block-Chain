import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/* Block Chain should maintain only limited block nodes to satisfy the functions
   You should not have the all the blocks added to the block chain in memory
   as it would overflow memory
 */

public class BlockChain {
   public static final int CUT_OFF_AGE = 10;

   // all information required in handling a block in block chain
   private class BlockNode {
      public Block b;
      public BlockNode parent;
      public ArrayList<BlockNode> children;
      public int height;
      // utxo pool for making a new block on top of this block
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

   // every block that a new block may still be built on, keyed by block hash
   private HashMap<ByteArrayWrapper, BlockNode> blockNodes;
   // head of the longest chain (oldest one on ties)
   private BlockNode maxHeightNode;
   // single global transaction pool
   private TransactionPool txPool;

   /* create an empty block chain with just a genesis block.
    * Assume genesis block is a valid block
    */
   public BlockChain(Block genesisBlock) {
      blockNodes = new HashMap<ByteArrayWrapper, BlockNode>();
      txPool = new TransactionPool();

      UTXOPool uPool = new UTXOPool();
      addCoinbaseToUTXOPool(genesisBlock, uPool);

      BlockNode genesisNode = new BlockNode(genesisBlock, null, uPool);
      blockNodes.put(new ByteArrayWrapper(genesisBlock.getHash()), genesisNode);
      maxHeightNode = genesisNode;
   }

   /* Get the maximum height block
    */
   public Block getMaxHeightBlock() {
      return maxHeightNode.b;
   }

   /* Get the UTXOPool for mining a new block on top of
    * max height block
    */
   public UTXOPool getMaxHeightUTXOPool() {
      return maxHeightNode.getUTXOPoolCopy();
   }

   /* Get the transaction pool to mine a new block
    */
   public TransactionPool getTransactionPool() {
      return new TransactionPool(txPool);
   }

   /* Add a block to block chain if it is valid.
    * For validity, all transactions should be valid
    * and block should be at height > (maxHeight - CUT_OFF_AGE).
    * For example, you can try creating a new block over genesis block
    * (block height 2) if blockChain height is <= CUT_OFF_AGE + 1.
    * As soon as height > CUT_OFF_AGE + 1, you cannot create a new block at height 2.
    * Return true of block is successfully added
    */
   public boolean addBlock(Block b) {
      if (b == null || b.getHash() == null)
         return false;

      // a new genesis block is never mined
      byte[] prevHash = b.getPrevBlockHash();
      if (prevHash == null)
         return false;

      // parent must be a block we still keep
      BlockNode parent = blockNodes.get(new ByteArrayWrapper(prevHash));
      if (parent == null)
         return false;

      // block must not be too far behind the longest chain
      int height = parent.height + 1;
      if (height <= maxHeightNode.height - CUT_OFF_AGE)
         return false;

      // every transaction in the block must be valid against the parent's pool,
      // and together they must form a valid set (no double spends)
      ArrayList<Transaction> txs = b.getTransactions();
      Transaction[] blockTxs = txs.toArray(new Transaction[0]);
      TxHandler handler = new TxHandler(parent.getUTXOPoolCopy());
      Transaction[] validTxs = handler.handleTxs(blockTxs);
      if (validTxs.length != blockTxs.length)
         return false;

      // pool after this block = parent's pool + block txs + coinbase
      UTXOPool uPool = handler.getUTXOPool();
      addCoinbaseToUTXOPool(b, uPool);

      BlockNode node = new BlockNode(b, parent, uPool);
      blockNodes.put(new ByteArrayWrapper(b.getHash()), node);

      // only a strictly taller block replaces the head, so ties keep the oldest
      if (node.height > maxHeightNode.height) {
         maxHeightNode = node;
         pruneOldBlocks();
      }

      // drop the block's transactions from the global pool (not restored on forks)
      for (Transaction tx : txs)
         txPool.removeTransaction(tx.getHash());

      return true;
   }

   /* Add a transaction in transaction pool
    */
   public void addTransaction(Transaction tx) {
      txPool.addTransaction(tx);
   }

   // add the outputs of a block's coinbase transaction to a UTXO pool
   private void addCoinbaseToUTXOPool(Block b, UTXOPool uPool) {
      Transaction coinbase = b.getCoinbase();
      if (coinbase == null)
         return;
      for (int i = 0; i < coinbase.numOutputs(); i++)
         uPool.addUTXO(new UTXO(coinbase.getHash(), i), coinbase.getOutput(i));
   }

   // forget blocks that no new block could ever be built on, to bound memory.
   // A new block at height h needs h > maxHeight - CUT_OFF_AGE, so its parent
   // has height >= maxHeight - CUT_OFF_AGE. Anything lower can be dropped.
   private void pruneOldBlocks() {
      int minHeight = maxHeightNode.height - CUT_OFF_AGE;
      Iterator<Map.Entry<ByteArrayWrapper, BlockNode>> it = blockNodes.entrySet().iterator();
      while (it.hasNext()) {
         BlockNode node = it.next().getValue();
         if (node.height < minHeight) {
            it.remove();
            // unlink so the dropped subtree can be garbage collected
            for (BlockNode child : node.children)
               child.parent = null;
            node.children.clear();
         }
      }
   }
}
