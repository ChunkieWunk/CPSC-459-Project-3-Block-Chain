# CPSC 459 – Project [3]: Block Chain

**Section #:** [01]

**Team:**
| Name | Email |
|------|-------|
| Ngoc Le | Ngocle23@csu.fullerton.edu |
| Calista Ruiz | calistaruiz@csu.fullerton.edu |
| Mohammad Chaudhry | mchaudhry@csu.fullerton.edu |
| Madhavan Iyer | madhavani@csu.fullerton.edu |

**Extra credit:** [No]

## Anything special about our submission

- `BlockChain.java` is the only code file we changed; all other `.java` files are the provided starter code.

## Overview

A node in a block-chain-based distributed consensus protocol. It receives blocks and transactions from the network and maintains an up-to-date block chain. Because forks can occur, blocks form a **tree**, not a list. The node keeps a UTXO pool for every block that a new block could still be built on, and one global transaction pool.

## Files

| File | Purpose |
|------|---------|
| `BlockChain.java` | **Our implementation.** Block tree, per-block UTXO pools, global transaction pool |
| `Block.java` | Block data structure (provided) |
| `BlockHandler.java` | Uses `BlockChain` to process new blocks, create blocks, and process transactions (provided) |
| `Transaction.java` | Transaction data structure with coinbase support (provided) |
| `TransactionPool.java` | Pool of pending transactions used when creating a block (provided) |
| `TxHandler.java` | Transaction validation, from Project 1 with some changes (provided) |
| `UTXO.java` | Unspent transaction output (provided) |
| `UTXOPool.java` | Collection of UTXOs (provided) |
| `ByteArrayWrapper.java` | Lets byte arrays be used as hash map keys (provided) |

## BlockChain API

```java
public static final int CUT_OFF_AGE = 10;

BlockChain(Block genesisBlock)              // chain containing only the (assumed valid) genesis block
Block getMaxHeightBlock()                   // head of the longest chain; oldest block on ties
UTXOPool getMaxHeightUTXOPool()             // UTXO pool for mining on top of the max-height block
TransactionPool getTransactionPool()        // global transaction pool
boolean addBlock(Block b)                   // validate and add a block; true on success
void addTransaction(Transaction tx)         // add a transaction to the global pool
```

## Design approach

- **Block tree:** Each block is wrapped in a `BlockNode` holding the block, its parent, its children, its height (genesis = 1), and the `UTXOPool` that results from applying that block. `getUTXOPoolCopy()` returns a copy so callers can't mutate the stored pool.
- **Lookup:** Nodes are stored in a `HashMap` keyed by block hash (via `ByteArrayWrapper`), so a new block's parent is found in constant time.
- **Max height:** The head of the chain is replaced only when a new block is **strictly taller**, so on ties the oldest block remains the head.
- **Validating `addBlock(b)`:**
  1. Reject a block with a null parent hash (genesis blocks are never mined).
  2. Reject a block whose parent is not in the tree.
  3. Reject a block whose height is not greater than `maxHeight - CUT_OFF_AGE`. For example, a block at height 2 (on top of genesis) is allowed only while the chain height is at most `CUT_OFF_AGE + 1`.
  4. Check that the block's transactions form a valid set against the **parent's** UTXO pool, using `TxHandler`.
  5. Add the block's coinbase output to the resulting UTXO pool, create the `BlockNode`, and update the max-height node.
  6. Remove the block's transactions from the global transaction pool.
- **Memory:** Blocks (and their UTXO pools) that fall more than `CUT_OFF_AGE` levels behind the max height are discarded, since no new block can be built on them.
- **Transaction pool:** One global pool. Transactions are added on receipt and removed when a block containing them is added or created. They are **not** restored after a fork switch. Owners must rebroadcast lost transactions. `getTransactionPool()` and `getMaxHeightUTXOPool()` return copies, so callers can't change the chain's internal state.

## Building and running

Using the provided autograder (copy `BlockChain.java` into the `grading` folder first):

```bash
# Windows (use : instead of ; on Linux/macOS)
javac -cp blockChainGrader.jar;algs4.jar;rsa.jar;. DropboxTestBlockChain.java
java -cp blockChainGrader.jar;rsa.jar;. DropboxTestBlockChain
```

The compiler warns that `finalize()` in the provided `Block.java` and `Transaction.java` is deprecated. This is harmless.

Requires JDK 8 or later.

## Assumptions

- Genesis blocks are never mined. A received block with a null parent hash returns `false`.
- A block's coinbase transaction can be spent in the very next block (no 100-block maturity).
- The coinbase value is constant at 25 coins.
- A block is valid if its transactions form a valid set. The set need not be maximal.
- No proof of work, so block hashes are not checked for leading zeros.
- Transactions dropped after a fork switch must be rebroadcast by their owners.
