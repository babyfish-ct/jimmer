package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.JSqlClient
import java.sql.Connection

open class MutationTrigger {

    private val changedList = ArrayList<ChangedData>()

    open fun modifyEntityTable(oldEntity: Any?, newEntity: Any?) {
        changedList.add(
            EntityChangedData(
                toLonelySnapshot(oldEntity),
                toLonelySnapshot(newEntity)
            )
        )
    }

    open fun insertMiddleTable(prop: ImmutableProp, sourceId: Any?, targetId: Any?) {
        changedList.add(AssociationChangedData(prop, sourceId, null, targetId))
    }

    open fun deleteMiddleTable(prop: ImmutableProp, sourceId: Any?, targetId: Any?) {
        changedList.add(AssociationChangedData(prop, sourceId, targetId, null))
    }

    open fun prepareSubmit(ctx: DraftContext) {
        if (changedList.isNotEmpty()) {
            for (changedData in changedList) {
                if (changedData is AssociationChangedData) {
                    changedData.sourceId = ctx.resolveObject(changedData.sourceId)
                    changedData.detachedTargetId = ctx.resolveObject(changedData.detachedTargetId)
                    changedData.attachedTargetId = ctx.resolveObject(changedData.attachedTargetId)
                }
            }
        }
    }

    open fun submit(sqlClient: JSqlClient, con: Connection?) {
        if (changedList.isNotEmpty()) {
            val triggers = sqlClient.getTriggers(true)
            for (changedData in changedList) {
                if (changedData is EntityChangedData) {
                    Internal.requiresNewDraftContext<Any?> {
                        triggers.fireEntityTableChange(
                            changedData.oldEntity,
                            changedData.newEntity,
                            con
                        )
                        null
                    }
                } else {
                    val data = changedData as AssociationChangedData
                    if (data.detachedTargetId == null) {
                        triggers.fireMiddleTableInsert(data.prop, data.sourceId, data.attachedTargetId, con)
                    } else {
                        triggers.fireMiddleTableDelete(data.prop, data.sourceId, data.detachedTargetId, con)
                    }
                }
            }
        }
    }

    private interface ChangedData

    private class EntityChangedData(
        val oldEntity: ImmutableSpi?,
        val newEntity: ImmutableSpi?
    ) : ChangedData {

        override fun toString(): String {
            return "ChangedEntity{" +
                "oldEntity=" + oldEntity +
                ", newEntity=" + newEntity +
                '}'
        }
    }

    private class AssociationChangedData(
        val prop: ImmutableProp,
        var sourceId: Any?,
        var detachedTargetId: Any?,
        var attachedTargetId: Any?
    ) : ChangedData {

        override fun toString(): String {
            return "ChangedAssociation{" +
                "prop=" + prop +
                ", sourceId=" + sourceId +
                ", detachedTargetId=" + detachedTargetId +
                ", attachedTargetId=" + attachedTargetId +
                '}'
        }
    }

    companion object {

        private fun toLonelySnapshot(obj: Any?): ImmutableSpi? {
            return if (obj != null) toLonely(obj as ImmutableSpi) else null
        }

        private fun toLonely(spi: ImmutableSpi?): ImmutableSpi? {
            if (spi == null) {
                return null
            }
            val type = spi.__type()
            return Internal.requiresNewDraftContext<ImmutableSpi> { ctx ->
                val draft = type.draftFactory.apply(ctx, null) as DraftSpi
                for (prop in type.props.values) {
                    if (prop.isColumnDefinition) {
                        val propId: PropId = prop.id
                        if (spi.__isLoaded(propId)) {
                            if (prop.isReference(TargetLevel.ENTITY)) {
                                draft.__set(propId, toIdOnly(spi.__get(propId) as ImmutableSpi?))
                            } else if (prop.isReference(TargetLevel.OBJECT)) {
                                draft.__set(propId, toLonely(spi.__get(propId) as ImmutableSpi?))
                            } else {
                                draft.__set(propId, spi.__get(propId))
                            }
                        }
                    }
                }
                ctx.resolveObject(draft as ImmutableSpi)
            }
        }

        private fun toIdOnly(spi: ImmutableSpi?): ImmutableSpi? {
            if (spi == null) {
                return null
            }
            val idPropId = spi.__type().idProp!!.id
            var id: Any? = spi.__get(idPropId)
            if (id is ImmutableSpi) {
                id = toLonelySnapshot(id)
            }
            return ImmutableObjects.makeIdOnly<ImmutableSpi>(spi.__type(), id)
        }
    }
}
