package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.mutation.UpsertMask
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.Collections
import java.util.function.Predicate

interface PropertyGetter : ValueGetter {

    fun alias(): String?

    fun prop(): ImmutableProp

    fun isInsertable(
        conflictProps: Collection<ImmutableProp>,
        mask: UpsertMask<*>?
    ): Boolean

    fun isUpdatable(
        conflictProps: Collection<ImmutableProp>,
        mask: UpsertMask<*>?
    ): Boolean

    companion object {

        @JvmStatic
        fun entityGetters(
            sqlClient: JSqlClientImplementor,
            type: ImmutableType,
            entity: ImmutableSpi?,
            propFilter: Predicate<ImmutableProp>?
        ): List<PropertyGetter> {
            val propertyGetters = ArrayList<PropertyGetter>()

            val idProp = type.idProp!!
            if (propFilter == null || propFilter.test(idProp)) {
                val idPropId = idProp.id
                if (entity == null || entity.__isLoaded(idPropId)) {
                    val value = if (entity != null) entity.__get(idPropId) else null
                    propertyGetters.addAll(
                        ScalarPropertyGetter.getters(
                            sqlClient,
                            null,
                            idProp,
                            AbstractValueGetter.createValueGetters(sqlClient, idProp, value)
                        )
                    )
                }
            }
            for (prop in type.props.values) {
                if (prop.isId) {
                    continue
                }
                if (propFilter != null && !propFilter.test(prop)) {
                    continue
                }
                if (prop.isTransient || prop.isFormula || prop.isView) {
                    continue
                }
                if (entity != null && !entity.__isLoaded(prop.id)) {
                    continue
                }
                val value = if (entity != null) entity.__get(prop.id) else null
                if (prop.isColumnDefinition && prop.isReference(TargetLevel.ENTITY)) {
                    val targetIdPropId = prop.targetType!!.idProp!!.id
                    if (value == null || (value as ImmutableSpi).__isLoaded(targetIdPropId)) {
                        propertyGetters.addAll(
                            ReferencePropertyGetter.getters(
                                null,
                                prop,
                                AbstractValueGetter.createValueGetters(
                                    sqlClient,
                                    prop,
                                    if (value != null) {
                                        (value as ImmutableSpi).__get(targetIdPropId)
                                    } else {
                                        null
                                    }
                                )
                            )
                        )
                    }
                } else {
                    propertyGetters.addAll(
                        ScalarPropertyGetter.getters(
                            sqlClient,
                            null,
                            prop,
                            AbstractValueGetter.createValueGetters(sqlClient, prop, value)
                        )
                    )
                }
            }
            return propertyGetters
        }

        @JvmStatic
        fun propertyGetters(
            sqlClient: JSqlClientImplementor,
            prop: ImmutableProp
        ): List<PropertyGetter> {
            if (prop.isReference(TargetLevel.ENTITY)) {
                return ReferencePropertyGetter.getters(
                    null,
                    prop,
                    AbstractValueGetter.createValueGetters(sqlClient, prop, null)
                )
            }
            return ScalarPropertyGetter.getters(
                sqlClient,
                null,
                prop,
                AbstractValueGetter.createValueGetters(sqlClient, prop, null)
            )
        }

        @JvmStatic
        fun discriminatorGetters(
            sqlClient: JSqlClientImplementor,
            prop: ImmutableProp,
            columnName: String
        ): List<PropertyGetter> =
            ScalarPropertyGetter.getters(
                sqlClient,
                null,
                prop,
                Collections.singletonList(
                    SimpleValueGetter(sqlClient, prop, prop, null, false, columnName, false)
                )
            )
    }
}
