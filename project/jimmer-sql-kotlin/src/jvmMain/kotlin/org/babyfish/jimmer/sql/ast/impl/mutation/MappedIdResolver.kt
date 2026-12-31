package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.MappedId
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import java.util.Objects

class MappedIdResolver(private val ctx: SaveContext) {

    fun resolve(drafts: List<DraftSpi>) {
        val mappedIds = ctx.path.type.mappedIds
        if (mappedIds.isEmpty()) {
            return
        }
        for (draft in drafts) {
            for (mappedId in mappedIds) {
                resolve(draft, mappedId)
            }
        }
    }

    private fun resolve(draft: DraftSpi, mappedId: MappedId) {
        val prop = mappedId.prop
        val propId = prop.id
        if (!draft.__isLoaded(propId)) {
            return
        }
        val target = draft.__get(propId) ?: return
        val targetSpi = target as ImmutableSpi
        val targetIdProp = mappedId.targetIdProp
        val targetIdPropId = targetIdProp.id
        if (!targetSpi.__isLoaded(targetIdPropId)) {
            throw ctx.prop(prop).createInconsistentMappedId(
                mappedId,
                "the target id property \"" +
                    targetIdProp +
                    "\" is not loaded"
            )
        }
        val targetId = targetSpi.__get(targetIdPropId)
        if (mappedId.isFull) {
            setFullId(draft, mappedId, targetId)
        } else {
            setPartialId(draft, mappedId, targetId)
        }
    }

    private fun setFullId(draft: DraftSpi, mappedId: MappedId, targetId: Any?) {
        val idProp = mappedId.idProp
        val idPropId = idProp.id
        if (draft.__isLoaded(idPropId)) {
            val id = draft.__get(idPropId)
            if (id != null && !Objects.equals(id, targetId)) {
                throw ctx.createInconsistentMappedId(
                    mappedId,
                    "the id value \"" +
                        id +
                        "\" does not match the target id value \"" +
                        targetId +
                        "\""
                )
            }
        }
        draft.__set(idPropId, targetId)
    }

    private fun setPartialId(draft: DraftSpi, mappedId: MappedId, targetId: Any?) {
        val idProp = mappedId.idProp
        val idPropId = idProp.id
        val idDraft: DraftSpi
        if (draft.__isLoaded(idPropId)) {
            val id = draft.__get(idPropId)
            idDraft = if (id != null) toDraft(draft, id) else newDraft(draft, idProp.targetType)
        } else {
            idDraft = newDraft(draft, idProp.targetType)
        }
        setPath(idDraft, mappedId, targetId)
        draft.__set(idPropId, idDraft)
    }

    private fun setPath(parent: DraftSpi, mappedId: MappedId, targetId: Any?) {
        var parentDraft = parent
        val path = mappedId.idPath
        for (i in 0 until path.size - 1) {
            val prop = path[i]
            val propId = prop.id
            val child: DraftSpi
            if (parentDraft.__isLoaded(propId)) {
                val value = parentDraft.__get(propId)
                child = if (value != null) toDraft(parentDraft, value) else newDraft(parentDraft, prop.targetType)
            } else {
                child = newDraft(parentDraft, prop.targetType)
            }
            parentDraft.__set(propId, child)
            parentDraft = child
        }
        val leafProp = path[path.size - 1]
        val leafPropId = leafProp.id
        if (parentDraft.__isLoaded(leafPropId)) {
            val value = parentDraft.__get(leafPropId)
            if (value != null && !Objects.equals(value, targetId)) {
                throw ctx.createInconsistentMappedId(
                    mappedId,
                    "the id path value \"" +
                        value +
                        "\" does not match the target id value \"" +
                        targetId +
                        "\""
                )
            }
        }
        parentDraft.__set(leafPropId, targetId)
    }

    private fun toDraft(owner: DraftSpi, value: Any?): DraftSpi =
        owner.__draftContext()!!.toDraftObject(value)

    private fun newDraft(owner: DraftSpi, type: ImmutableType): DraftSpi =
        type.draftFactory.apply(
            owner.__draftContext()!!,
            null
        ) as DraftSpi
}
