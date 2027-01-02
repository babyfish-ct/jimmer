package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import java.util.Collections
import java.util.IdentityHashMap

object SaveBatches {

    @JvmStatic
    fun of(
        shape: Shape,
        entities: EntityCollection<DraftSpi>,
        mode: SaveMode,
        originalMode: SaveMode
    ): Batch<DraftSpi> {
        return object : Batch<DraftSpi> {

            override fun shape(): Shape {
                return shape
            }

            override fun entities(): EntityCollection<DraftSpi> {
                return entities
            }

            override fun mode(): SaveMode {
                return mode
            }

            override fun originalMode(): SaveMode {
                return originalMode
            }
        }
    }

    @JvmStatic
    fun associationBatches(
        preHandler: PreHandler,
        acceptedDrafts: Set<DraftSpi>?
    ): Iterable<Batch<DraftSpi>> {
        return if (acceptedDrafts != null) {
            filter(preHandler.associationBatches(), acceptedDrafts)
        } else {
            preHandler.associationBatches()
        }
    }

    @JvmStatic
    fun selfBatches(
        preHandler: PreHandler,
        acceptedDrafts: Set<DraftSpi>?
    ): Iterable<Batch<DraftSpi>> {
        return if (acceptedDrafts != null) {
            filter(preHandler.batches(), acceptedDrafts)
        } else {
            preHandler.batches()
        }
    }

    @JvmStatic
    fun selfBatches(
        operations: List<SaveOperation>,
        selfResults: List<SaveSelfResult>
    ): Iterable<Batch<DraftSpi>> {
        val batches = ArrayList<Batch<DraftSpi>>()
        for (i in operations.indices) {
            val operation = operations[i]
            val selfResult = selfResults[i]
            for (batch in selfBatches(operation.preHandler, selfResult.acceptedDrafts)) {
                batches.add(batch)
            }
        }
        return batches
    }

    @JvmStatic
    fun acceptedDrafts(
        operations: List<SaveOperation>,
        selfResults: List<SaveSelfResult>
    ): Set<DraftSpi> {
        val acceptedDrafts: MutableSet<DraftSpi> =
            Collections.newSetFromMap(IdentityHashMap<DraftSpi, Boolean>())
        for (i in operations.indices) {
            val operation = operations[i]
            val operationAcceptedDrafts = selfResults[i].acceptedDrafts
            if (operationAcceptedDrafts != null) {
                acceptedDrafts.addAll(operationAcceptedDrafts)
            } else {
                acceptedDrafts.addAll(operation.drafts)
            }
        }
        return acceptedDrafts
    }

    @JvmStatic
    fun drafts(drafts: List<DraftSpi>, acceptedDrafts: Set<DraftSpi>?): List<DraftSpi> {
        if (acceptedDrafts == null) {
            return drafts
        }
        val filteredDrafts = ArrayList<DraftSpi>(acceptedDrafts.size)
        for (draft in drafts) {
            if (acceptedDrafts.contains(draft)) {
                filteredDrafts.add(draft)
            }
        }
        return filteredDrafts
    }

    @JvmStatic
    fun acceptedRowCounts(size: Int): IntArray {
        val rowCounts = IntArray(size)
        java.util.Arrays.fill(rowCounts, 1)
        return rowCounts
    }

    @JvmStatic
    fun collectAcceptedDrafts(
        output: MutableSet<DraftSpi>,
        entities: EntityCollection<DraftSpi>,
        rowCounts: IntArray
    ) {
        var index = 0
        for (item in entities.items()) {
            if (index < rowCounts.size && rowCounts[index++] != 0) {
                output.add(item.getEntity())
            }
        }
    }

    private fun filter(
        batches: Iterable<Batch<DraftSpi>>,
        acceptedDrafts: Set<DraftSpi>
    ): Iterable<Batch<DraftSpi>> {
        val filteredBatches = ArrayList<Batch<DraftSpi>>()
        for (batch in batches) {
            val entities = EntityList<DraftSpi>()
            for (draft in batch.entities()) {
                if (acceptedDrafts.contains(draft)) {
                    entities.add(draft)
                }
            }
            if (!entities.isEmpty()) {
                filteredBatches.add(FilteredBatch(batch, entities))
            }
        }
        return filteredBatches
    }

    private class FilteredBatch(
        private val base: Batch<DraftSpi>,
        private val entities: EntityCollection<DraftSpi>
    ) : Batch<DraftSpi> {

        override fun shape(): Shape {
            return base.shape()
        }

        override fun entities(): EntityCollection<DraftSpi> {
            return entities
        }

        override fun mode(): SaveMode {
            return base.mode()
        }

        override fun originalMode(): SaveMode {
            return base.originalMode()
        }
    }
}
