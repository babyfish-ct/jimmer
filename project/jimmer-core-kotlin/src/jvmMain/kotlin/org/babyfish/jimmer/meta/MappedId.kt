package org.babyfish.jimmer.meta

import org.babyfish.jimmer.sql.GeneratedValue
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.MapsId
import org.babyfish.jimmer.sql.OneToOne
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.meta.impl.annotationType
import org.babyfish.jimmer.sql.meta.MultipleJoinColumns
import java.util.ArrayList
import java.util.Collections
import java.util.regex.Pattern

class MappedId private constructor(
    val prop: ImmutableProp,
    val idProp: ImmutableProp,
    val idPath: List<ImmutableProp>
) {

    val targetIdProp: ImmutableProp
        get() = unsafeCast(prop.targetType?.idProp)

    val isFull: Boolean
        get() = idPath.isEmpty()

    fun getColumns(strategy: MetadataStrategy): List<Column> {
        val idProp = this.idProp
        val targetIdProp = this.targetIdProp
        val sourceDefinition = sourceDefinition(strategy)
        val joinDefinition = prop.getStorage<ColumnDefinition>(strategy)!!
        val targetDefinition = targetIdProp.getStorage<ColumnDefinition>(strategy)!!
        val size = joinDefinition.size()
        if (sourceDefinition.size() != size) {
            throw illegal(
                "the mapped id path \"" +
                    pathText() +
                    "\" has " +
                    sourceDefinition.size() +
                    " column(s), but the join columns have " +
                    size +
                    " column(s)"
            )
        }
        if (targetDefinition.size() != size) {
            throw illegal(
                "the target id property \"" +
                    targetIdProp +
                    "\" has " +
                    targetDefinition.size() +
                    " column(s), but the join columns have " +
                    size +
                    " column(s)"
            )
        }
        val columns = ArrayList<Column>(size)
        for (i in 0 until size) {
            val targetColumnName = referencedColumnName(joinDefinition, i, targetDefinition)
            val targetIndex = targetDefinition.indexByComparableIdentifier(targetColumnName)
            if (targetIndex == -1) {
                throw illegal(
                    "the referenced column \"" +
                        targetColumnName +
                        "\" is not a column of the target id property \"" +
                        targetIdProp +
                        "\""
                )
            }
            val sourceColumnName = joinDefinition.name(i)
            val sourceIndex = sourceDefinition.indexByComparableIdentifier(sourceColumnName)
            if (sourceIndex == -1) {
                throw illegal(
                    "the join column \"" +
                        sourceColumnName +
                        "\" is not a column of the mapped id path \"" +
                        pathText() +
                        "\""
                )
            }
            columns.add(
                Column(
                    sourceColumnName,
                    targetColumnName,
                    idProp.getStorage<ColumnDefinition>(strategy)!!,
                    targetDefinition,
                    sourceIndex,
                    targetIndex
                )
            )
        }
        return Collections.unmodifiableList(columns)
    }

    private fun sourceDefinition(strategy: MetadataStrategy): ColumnDefinition {
        val idDefinition = idProp.getStorage<ColumnDefinition>(strategy)!!
        if (idPath.isEmpty()) {
            return idDefinition
        }
        if (idDefinition !is EmbeddedColumns) {
            throw illegal(
                "the non-empty value \"" +
                    pathText() +
                    "\" requires the id property \"" +
                    idProp +
                    "\" to be embedded"
            )
        }
        return idDefinition.partial(pathText())
    }

    private fun pathText(): String {
        if (idPath.isEmpty()) {
            return ""
        }
        val builder = StringBuilder()
        for (prop in idPath) {
            if (builder.isNotEmpty()) {
                builder.append('.')
            }
            builder.append(prop.name)
        }
        return builder.toString()
    }

    private fun referencedColumnName(
        joinDefinition: ColumnDefinition,
        index: Int,
        targetDefinition: ColumnDefinition
    ): String {
        if (joinDefinition is MultipleJoinColumns) {
            return joinDefinition.referencedName(index)
        }
        return targetDefinition.name(index)
    }

    private fun illegal(reason: String): ModelException =
        ModelException(
            "Illegal property \"" +
                prop +
                "\", it cannot be decorated by @" +
                MapsId::class.java.name +
                " because " +
                reason
        )

    class Column internal constructor(
        val sourceName: String,
        val targetName: String,
        val idDefinition: ColumnDefinition,
        val targetIdDefinition: ColumnDefinition,
        val sourceIndex: Int,
        val targetIndex: Int
    )

    companion object {

        private val DOT_PATTERN = Pattern.compile("\\.")

        @Suppress("UNCHECKED_CAST")
        private fun <T> unsafeCast(value: Any?): T = value as T

        @JvmStatic
        fun resolve(type: ImmutableType): List<MappedId> {
            val mappedIds = ArrayList<MappedId>()
            for (prop in type.props.values) {
                val mapsId = prop.getAnnotation(MapsId::class.java)
                if (mapsId != null) {
                    mappedIds.add(of(type, prop, mapsId))
                }
            }
            if (mappedIds.isEmpty()) {
                return Collections.emptyList<MappedId>()
            }
            validateNoPathOverlap(mappedIds)
            return Collections.unmodifiableList(mappedIds)
        }

        private fun of(ownerType: ImmutableType, prop: ImmutableProp, mapsId: MapsId): MappedId {
            validateAssociation(prop)
            val idProp: ImmutableProp? = ownerType.idProp
            if (idProp == null) {
                throw illegal(prop, "the owner type has no id property")
            }
            val targetIdProp: ImmutableProp? = prop.targetType!!.idProp
            if (targetIdProp == null) {
                throw illegal(prop, "the target type has no id property")
            }
            val path = resolvePath(idProp, mapsId.value)
            val sourceType = if (path.isEmpty()) {
                idProp.returnClass
            } else {
                path[path.size - 1].returnClass
            }
            if (sourceType != targetIdProp.returnClass) {
                throw illegal(
                    prop,
                    "the type of the mapped id path \"" +
                        mapsId.value +
                        "\" is \"" +
                        sourceType.name +
                        "\", but the target id type is \"" +
                        targetIdProp.returnClass.name +
                        "\""
                )
            }
            if (idProp.getAnnotation(GeneratedValue::class.java) != null) {
                throw illegal(prop, "the declaring id property \"" + idProp + "\" is generated")
            }
            return MappedId(prop, idProp, path)
        }

        private fun validateAssociation(prop: ImmutableProp) {
            if (!prop.isReference(TargetLevel.ENTITY)) {
                throw illegal(prop, "it is not a reference property")
            }
            val associationType = prop.associationAnnotation!!.annotationType()
            if (associationType != OneToOne::class.java &&
                associationType != ManyToOne::class.java
            ) {
                throw illegal(prop, "it is neither one-to-one nor many-to-one")
            }
            if (prop.mappedBy != null) {
                throw illegal(prop, "it is not an owning association")
            }
            if (!prop.isColumnDefinition) {
                throw illegal(prop, "it is not mapped by join columns")
            }
            if (prop.isRemote) {
                throw illegal(prop, "it is remote")
            }
        }

        private fun resolvePath(idProp: ImmutableProp, pathText: String): List<ImmutableProp> {
            if (pathText.isEmpty()) {
                return Collections.emptyList<ImmutableProp>()
            }
            if (!idProp.isEmbedded(EmbeddedLevel.SCALAR)) {
                throw illegal(
                    idProp,
                    "the non-empty maps-id path \"" +
                        pathText +
                        "\" requires embedded id"
                )
            }
            var type: ImmutableType? = idProp.targetType
            val path = ArrayList<ImmutableProp>()
            val names = DOT_PATTERN.split(pathText)
            for (i in names.indices) {
                val name = names[i]
                val prop = type!!.props[name]
                if (prop == null) {
                    throw illegal(
                        idProp,
                        "the maps-id path \"" +
                            pathText +
                            "\" cannot be resolved because there is no property \"" +
                            name +
                            "\" in \"" +
                            type +
                            "\""
                    )
                }
                path.add(prop)
                type = prop.targetType
                if (type == null && i + 1 < names.size) {
                    throw illegal(
                        idProp,
                        "the maps-id path \"" +
                            pathText +
                            "\" cannot be resolved through the scalar property \"" +
                            prop +
                            "\""
                    )
                }
            }
            return Collections.unmodifiableList(path)
        }

        private fun validateNoPathOverlap(mappedIds: List<MappedId>) {
            for (i in mappedIds.indices) {
                for (ii in i + 1 until mappedIds.size) {
                    val a = mappedIds[i]
                    val b = mappedIds[ii]
                    if (isPrefix(a.idPath, b.idPath) || isPrefix(b.idPath, a.idPath)) {
                        throw illegal(
                            b.prop,
                            "its mapped id path overlaps with the path of \"" +
                                a.prop +
                                "\""
                        )
                    }
                }
            }
        }

        private fun isPrefix(a: List<ImmutableProp>, b: List<ImmutableProp>): Boolean {
            if (a.size > b.size) {
                return false
            }
            for (i in a.indices) {
                if (a[i] !== b[i]) {
                    return false
                }
            }
            return true
        }

        private fun illegal(prop: ImmutableProp, reason: String): ModelException =
            ModelException(
                "Illegal property \"" +
                    prop +
                    "\", it cannot be decorated by @" +
                    MapsId::class.java.name +
                    " because " +
                    reason
            )
    }
}
