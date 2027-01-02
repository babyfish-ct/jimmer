package org.babyfish.jimmer.meta.impl

import org.babyfish.jimmer.Formula
import org.babyfish.jimmer.Immutable
import org.babyfish.jimmer.Scalar
import org.babyfish.jimmer.client.TNullable
import org.babyfish.jimmer.sql.*
import java.util.Collections
import java.util.function.Function

@JvmSuppressWildcards
open class PropDescriptor(
    val type: Type,
    annotationTypes: Set<Class<out Annotation>>,
    val isNullable: Boolean
) {

    // For performance, "Collections.unmodifiedCollection" is not called
    val annotationTypes: Collection<Class<out Annotation>> = annotationTypes

    fun isPresent(annotationType: Class<out Annotation>): Boolean = annotationTypes.contains(annotationType)

    enum class Type(
        val annotationType: Class<out Annotation>?,
        val isAssociation: Boolean
    ) {
        TRANSIENT(Transient::class.java, false),
        ID(Id::class.java, false),
        VERSION(Version::class.java, false),
        LOGICAL_DELETED(LogicalDeleted::class.java, false),
        DISCRIMINATOR(Discriminator::class.java, false),
        FORMULA(Formula::class.java, false),
        BASIC(null, false),
        ONE_TO_ONE(OneToOne::class.java, true),
        MANY_TO_ONE(ManyToOne::class.java, true),
        ONE_TO_MANY(OneToMany::class.java, true),
        MANY_TO_MANY(ManyToMany::class.java, true),
        ID_VIEW(IdView::class.java, false),
        MANY_TO_MANY_VIEW(ManyToManyView::class.java, true);

        override fun toString(): String = name.lowercase().replace('_', '-')
    }

    class Builder(
        private val isKotlinType: Boolean,
        private val typeText: String,
        private val typeAnnotationType: Class<out Annotation>?,
        private val propText: String,
        private val elementText: String,
        private val elementAnnotationType: Class<out Annotation>?,
        private val isList: Boolean,
        private val explicitNullable: Boolean?,
        private val exceptionCreator: Function<String, RuntimeException>
    ) {

        private var annotationTypes: MutableSet<Class<out Annotation>>? = null

        private var explicitType: Class<out Annotation>? = null

        private var implicitMap: MutableMap<Type, MutableSet<Class<out Annotation>>>? = null

        private var annotationNullity: AnnotationNullity? = null

        private var hasMappedBy: Boolean = false

        fun add(annotationTypeName: String): Builder {
            val annotationType = ANNOTATION_MAP[annotationTypeName]
            if (annotationType != null) {
                add(annotationType)
            }
            addAsNullityAnnotation(annotationTypeName)
            return this
        }

        fun add(annotationType: Class<out Annotation>): Builder {
            addAsSqlAnnotation(annotationType)
            addAsNullityAnnotation(annotationType.name)
            return this
        }

        private fun addAsSqlAnnotation(annotationType: Class<out Annotation>) {
            if (SQL_ANNOTATION_TYPES.contains(annotationType)) {
                val declaringTypes =
                    if (annotationType == Column::class.java ||
                        annotationType == PropOverrides::class.java ||
                        annotationType == PropOverride::class.java ||
                        annotationType == Scalar::class.java ||
                        annotationType == Serialized::class.java ||
                        annotationType == Formula::class.java
                    ) {
                        VALUE_ANNOTATION_TYPES
                    } else {
                        REF_ANNOTATION_TYPES
                    }
                if (annotationType != Scalar::class.java && declaringTypes.none { it == typeAnnotationType }) {
                    throw exceptionCreator.apply(
                        "It cannot be decorated by @" +
                            annotationType.name +
                            " because the declaring type \"" +
                            typeText +
                            "\" is not decorated by " +
                            declaringTypes.map { it.name }
                    )
                }
                val ats = annotationTypes ?: LinkedHashSet<Class<out Annotation>>().also { annotationTypes = it }
                if (ats.add(annotationType)) {
                    val type = TYPE_MAP[annotationType]
                    if (type != null && FAMILY_MAP.containsKey(type)) {
                        val explicit = explicitType
                        if (explicit != null) {
                            if (!isCompatibleAdditionalAnnotation(explicit, annotationType)) {
                                conflict(explicit, annotationType)
                            }
                            if (annotationType == Discriminator::class.java) {
                                explicitType = Discriminator::class.java
                            }
                        } else {
                            explicitType = annotationType
                        }
                    } else if (explicitType == null) {
                        val set = INVERSE_MAP[annotationType]
                            ?: throw AssertionError(
                                "Internal bug: Can not determine primary annotation type by @" +
                                    annotationType.name
                            )
                        val newImplicitMap = LinkedHashMap<Type, MutableSet<Class<out Annotation>>>()
                        for (implicitType in set) {
                            newImplicitMap
                                .getOrPut(implicitType) { LinkedHashSet<Class<out Annotation>>() }
                                .add(annotationType)
                        }
                        val oldImplicitMap = implicitMap
                        if (oldImplicitMap == null) {
                            implicitMap = newImplicitMap
                        } else if (oldImplicitMap.keys.none { newImplicitMap.containsKey(it) }) {
                            conflict(oldImplicitMap.values.first().first(), annotationType)
                        } else {
                            val itr = oldImplicitMap.entries.iterator()
                            while (itr.hasNext()) {
                                val e = itr.next()
                                val newSet = newImplicitMap[e.key]
                                if (newSet == null) {
                                    itr.remove()
                                } else {
                                    e.value.addAll(newSet)
                                }
                            }
                        }
                    }
                }
            }
        }

        private fun addAsNullityAnnotation(annotationTypeName: String) {
            if (annotationTypeName.endsWith(".Null") ||
                annotationTypeName.endsWith(".Nullable") ||
                annotationTypeName == "org.babyfish.jimmer.client.TNullable"
            ) {
                addNullityAnnotation(annotationTypeName, true)
            } else if (annotationTypeName.endsWith(".NotNull") || annotationTypeName.endsWith(".NonNull")) {
                addNullityAnnotation(annotationTypeName, false)
            }
        }

        fun hasMappedBy(): Builder {
            hasMappedBy = true
            return this
        }

        private fun isCompatibleAdditionalAnnotation(
            explicitType: Class<out Annotation>?,
            annotationType: Class<out Annotation>
        ): Boolean {
            return explicitType == Discriminator::class.java && annotationType == Key::class.java ||
                explicitType == Key::class.java && annotationType == Discriminator::class.java ||
                explicitType == Discriminator::class.java && annotationType == Column::class.java ||
                explicitType == Column::class.java && annotationType == Discriminator::class.java
        }

        fun build(): PropDescriptor {
            val annotationTypes = this.annotationTypes
            if (annotationTypes == null) {
                validateReturnType(Type.BASIC)
                return PropDescriptor(Type.BASIC, Collections.emptySet(), determineNullable(Type.BASIC))
            }

            if (annotationTypes.contains(JoinColumns::class.java) && annotationTypes.contains(JoinTable::class.java)) {
                conflict(JoinColumns::class.java, JoinTable::class.java)
            }
            if (annotationTypes.contains(JoinColumn::class.java) && annotationTypes.contains(JoinTable::class.java)) {
                conflict(JoinColumn::class.java, JoinTable::class.java)
            }
            if (annotationTypes.contains(JoinColumns::class.java) && annotationTypes.contains(JoinSql::class.java)) {
                conflict(JoinColumns::class.java, JoinSql::class.java)
            }
            if (annotationTypes.contains(JoinColumn::class.java) && annotationTypes.contains(JoinSql::class.java)) {
                conflict(JoinColumn::class.java, JoinSql::class.java)
            }
            if (annotationTypes.contains(JoinTable::class.java) && annotationTypes.contains(JoinSql::class.java)) {
                conflict(JoinTable::class.java, JoinSql::class.java)
            }
            if (annotationTypes.contains(Key::class.java) && annotationTypes.contains(JoinTable::class.java)) {
                conflict(Key::class.java, JoinTable::class.java)
            }
            if (annotationTypes.contains(Key::class.java) && annotationTypes.contains(JoinSql::class.java)) {
                conflict(Key::class.java, JoinSql::class.java)
            }
            if (annotationTypes.contains(PropOverrides::class.java) && annotationTypes.contains(Column::class.java)) {
                conflict(PropOverrides::class.java, Column::class.java)
            }
            if (annotationTypes.contains(PropOverride::class.java) && annotationTypes.contains(Column::class.java)) {
                conflict(PropOverride::class.java, Column::class.java)
            }
            if (elementAnnotationType == Embeddable::class.java && annotationTypes.contains(Column::class.java)) {
                throw exceptionCreator.apply(
                    "embedded property cannot be decorated by @" +
                        Column::class.java.name
                )
            }
            if (elementAnnotationType != Embeddable::class.java && annotationTypes.contains(PropOverride::class.java)) {
                throw exceptionCreator.apply(
                    "only embedded property cannot be decorated by @" +
                        PropOverride::class.java.name
                )
            }
            if (elementAnnotationType != Embeddable::class.java && annotationTypes.contains(PropOverrides::class.java)) {
                throw exceptionCreator.apply(
                    "only embedded property cannot be decorated by @" +
                        PropOverrides::class.java.name
                )
            }

            val type: Type
            val explicit = explicitType
            if (explicit != null) {
                type = TYPE_MAP[explicit]!!
            } else {
                val implicit = implicitMap!!
                type = when {
                    implicit.size == 1 -> implicit.keys.first()
                    implicit.containsKey(Type.BASIC) -> Type.BASIC
                    else -> throw exceptionCreator.apply(
                        "there are not enough annotations to determine that " +
                            "the current property belongs to one of the following types: " +
                            implicit.keys
                    )
                }
            }
            val expectedAnnotationTypes = FAMILY_MAP[type]
            for (annotationType in annotationTypes) {
                if (annotationType != type.annotationType &&
                    !(expectedAnnotationTypes?.contains(annotationType) == true) &&
                    !isCompatibleAdditionalAnnotation(type.annotationType, annotationType)
                ) {
                    throw exceptionCreator.apply(
                        "the " +
                            type +
                            " property cannot be decorated by @" +
                            annotationType.name
                    )
                }
            }
            validateList(type)
            validateReturnType(type)
            val isNullable = determineNullable(type)
            if (hasMappedBy) {
                for (annotationType in annotationTypes) {
                    if (ASSOCIATION_STORAGE_ANNOTATION_TYPES.contains(annotationType)) {
                        throw exceptionCreator.apply(
                            "it cannot be decorated by @" +
                                annotationType.name +
                                " because another annotation @" +
                                type.annotationType!!.name +
                                " has the argument `mappedBy`"
                        )
                    }
                }
                if (type == Type.ONE_TO_ONE && !isNullable) {
                    throw exceptionCreator.apply(
                        "its annotation @" +
                            type.annotationType!!.name +
                            " has the argument `mappedBy` so that it must be nullable"
                    )
                }
            }
            return PropDescriptor(type, annotationTypes, isNullable)
        }

        private fun validateList(type: Type) {
            when (type) {
                Type.TRANSIENT,
                Type.ID_VIEW -> {
                }
                Type.ONE_TO_MANY,
                Type.MANY_TO_MANY,
                Type.MANY_TO_MANY_VIEW -> {
                    if (!isList) {
                        throw exceptionCreator.apply(
                            "it is not list so that it cannot be decorated by @" +
                                type.annotationType!!.name
                        )
                    }
                }
                else -> {
                    if (type.isAssociation && isList) {
                        throw exceptionCreator.apply(
                            "list association property must be decorated by @" +
                                OneToMany::class.java.name +
                                ", @" +
                                ManyToMany::class.java.name +
                                " or @" +
                                ManyToManyView::class.java.name
                        )
                    }
                }
            }
        }

        private fun validateReturnType(type: Type) {
            if (type.isAssociation && elementAnnotationType != Entity::class.java) {
                throw exceptionCreator.apply(
                    "it is association property so that its target type \"" +
                        elementText +
                        "\" must be decorated by @" +
                        Entity::class.java.name
                )
            }
            if (typeAnnotationType == Immutable::class.java) {
                return
            }
            if (elementAnnotationType == Entity::class.java && type != Type.TRANSIENT && !type.isAssociation) {
                if (isList) {
                    throw exceptionCreator.apply(
                        "it must be decorated by \"@" +
                            OneToMany::class.java.name +
                            "\" \"@" +
                            ManyToMany::class.java.name +
                            "\" or \"@" +
                            ManyToManyView::class.java.name +
                            "\""
                    )
                } else {
                    throw exceptionCreator.apply(
                        "it must be decorated by \"@" +
                            ManyToOne::class.java.name +
                            "\" or \"@" +
                            OneToOne::class.java.name +
                            "\""
                    )
                }
            }
            if (type != Type.TRANSIENT &&
                !type.isAssociation &&
                !isList &&
                elementAnnotationType != null &&
                elementAnnotationType != Embeddable::class.java
            ) {
                throw exceptionCreator.apply(
                    "it is not association property, its target type \"" +
                        elementText +
                        "\" is immutable type, immutable type is not enough, please use \"@" +
                        Embeddable::class.java.name +
                        "\""
                )
            }
        }

        private fun addNullityAnnotation(annotationTypeName: String, nullable: Boolean) {
            val explicitNullable = this.explicitNullable
            if (explicitNullable != null) {
                if (isKotlinType) {
                    throw exceptionCreator.apply(
                        "it is unnecessary to use \"@" +
                            annotationTypeName +
                            "\" in kotlin"
                    )
                } else if (explicitNullable != nullable) {
                    throw exceptionCreator.apply(
                        "it cannot be decorated by \"@" +
                            annotationTypeName +
                            "\" which let the property be " +
                            (if (nullable) "nullable" else "nonnull") +
                            " because the property type \"" +
                            elementText +
                            "\" can only be " +
                            (if (explicitNullable) "nullable" else "nonnull")
                    )
                }
            }
            val annotationNullity = this.annotationNullity
            if (annotationNullity != null) {
                if (annotationNullity.isNullable != nullable) {
                    throw exceptionCreator.apply(
                        "it cannot be decorated by both @" +
                            annotationNullity.annotationTypeName +
                            " and @" +
                            annotationTypeName
                    )
                }
            } else {
                this.annotationNullity = AnnotationNullity(annotationTypeName, nullable)
            }
        }

        private fun determineNullable(type: Type): Boolean {
            val specifiedNullable = explicitNullable ?: (annotationNullity?.isNullable == true)
            when (type) {
                Type.ID,
                Type.VERSION,
                Type.ONE_TO_MANY,
                Type.MANY_TO_MANY -> {
                    if (specifiedNullable) {
                        throw exceptionCreator.apply(
                            "it cannot be nullable because it is " +
                                type +
                                " property"
                        )
                    }
                }
                Type.ONE_TO_ONE,
                Type.MANY_TO_ONE -> {
                    if (annotationTypes?.contains(JoinTable::class.java) == true && !specifiedNullable) {
                        throw exceptionCreator.apply(
                            "the " +
                                type +
                                " property decorated by @" +
                                JoinTable::class.java +
                                " must be nullable"
                        )
                    }
                }
                Type.ID_VIEW -> {
                    if (isList) {
                        if (specifiedNullable) {
                            throw exceptionCreator.apply(
                                "the list property cannot be nullable"
                            )
                        }
                    }
                }
                else -> {
                }
            }
            return specifiedNullable
        }

        private fun conflict(annotationType1: Class<*>, annotationType2: Class<*>) {
            throw exceptionCreator.apply(
                "it cannot be decorated by both @" +
                    annotationType1.name +
                    " and @" +
                    annotationType2.name
            )
        }

        companion object {

            private val TYPE_MAP: Map<Class<out Annotation>, Type> = linkedMapOf<Class<out Annotation>, Type>(
                Transient::class.java to Type.TRANSIENT,
                Id::class.java to Type.ID,
                Version::class.java to Type.VERSION,
                LogicalDeleted::class.java to Type.LOGICAL_DELETED,
                Discriminator::class.java to Type.DISCRIMINATOR,
                Formula::class.java to Type.FORMULA,
                OneToOne::class.java to Type.ONE_TO_ONE,
                ManyToOne::class.java to Type.MANY_TO_ONE,
                OneToMany::class.java to Type.ONE_TO_MANY,
                ManyToMany::class.java to Type.MANY_TO_MANY,
                IdView::class.java to Type.ID_VIEW,
                ManyToManyView::class.java to Type.MANY_TO_MANY_VIEW
            )

            private fun annotationSet(vararg classes: Class<out Annotation>): Set<Class<out Annotation>> =
                setOf(*classes)

            private val FAMILY_MAP: Map<Type, Set<Class<out Annotation>>> = linkedMapOf<Type, Set<Class<out Annotation>>>(
                Type.TRANSIENT to annotationSet(),
                Type.ID to annotationSet(Column::class.java, PropOverrides::class.java, PropOverride::class.java, DatabaseDefault::class.java),
                Type.VERSION to annotationSet(Column::class.java, Default::class.java, DatabaseDefault::class.java, ExcludeFromAllScalars::class.java),
                Type.LOGICAL_DELETED to annotationSet(LogicalDeleted::class.java, Column::class.java, Default::class.java, DatabaseDefault::class.java, ExcludeFromAllScalars::class.java),
                Type.DISCRIMINATOR to annotationSet(Discriminator::class.java),
                Type.FORMULA to annotationSet(Formula::class.java),
                Type.BASIC to annotationSet(Key::class.java, Column::class.java, PropOverrides::class.java, PropOverride::class.java, Scalar::class.java, Serialized::class.java, Default::class.java, DatabaseDefault::class.java, ExcludeFromAllScalars::class.java),
                Type.ONE_TO_ONE to annotationSet(Key::class.java, OnDissociate::class.java, JoinColumns::class.java, JoinColumn::class.java, JoinTable::class.java, MapsId::class.java),
                Type.MANY_TO_ONE to annotationSet(Key::class.java, OnDissociate::class.java, JoinColumns::class.java, JoinColumn::class.java, JoinTable::class.java, MapsId::class.java),
                Type.ONE_TO_MANY to annotationSet(),
                Type.MANY_TO_MANY to annotationSet(JoinTable::class.java, JoinSql::class.java),
                Type.ID_VIEW to annotationSet(),
                Type.MANY_TO_MANY_VIEW to annotationSet()
            )

            private val INVERSE_MAP: Map<Class<out Annotation>, MutableSet<Type>> =
                linkedMapOf<Class<out Annotation>, MutableSet<Type>>().apply {
                    for ((type, annotations) in FAMILY_MAP) {
                        for (annotationType in annotations) {
                            getOrPut(annotationType) { LinkedHashSet() }.add(type)
                        }
                    }
                }

            private val SQL_ANNOTATION_TYPES: MutableSet<Class<out Annotation>> =
                LinkedHashSet<Class<out Annotation>>().apply {
                    for ((type, annotations) in FAMILY_MAP) {
                        type.annotationType?.let { add(it) }
                        addAll(annotations)
                    }
                }

            private val ANNOTATION_MAP: Map<String, Class<out Annotation>> =
                linkedMapOf<String, Class<out Annotation>>().apply {
                    for (annotationType in SQL_ANNOTATION_TYPES) {
                        put(annotationType.name, annotationType)
                    }
                    put(javax.validation.constraints.Null::class.java.name, javax.validation.constraints.Null::class.java)
                    put(org.jetbrains.annotations.Nullable::class.java.name, org.jetbrains.annotations.Nullable::class.java)
                    put(TNullable::class.java.name, TNullable::class.java)
                    put(javax.validation.constraints.NotNull::class.java.name, javax.validation.constraints.NotNull::class.java)
                    put(org.jetbrains.annotations.NotNull::class.java.name, org.jetbrains.annotations.NotNull::class.java)
                }

            private val VALUE_ANNOTATION_TYPES: Set<Class<out Annotation>> =
                annotationSet(Entity::class.java, MappedSuperclass::class.java, Embeddable::class.java)

            private val REF_ANNOTATION_TYPES: Set<Class<out Annotation>> =
                annotationSet(Entity::class.java, MappedSuperclass::class.java)

            private val ASSOCIATION_STORAGE_ANNOTATION_TYPES: Set<Class<out Annotation>> =
                annotationSet(JoinColumns::class.java, JoinColumn::class.java, JoinTable::class.java, JoinSql::class.java)
        }
    }

    private class AnnotationNullity(
        val annotationTypeName: String,
        val isNullable: Boolean
    ) {

        override fun toString(): String =
            "AnnotationNullity{annotationTypeName='$annotationTypeName', isNullable=$isNullable}"
    }

    companion object {

        @JvmField
        val MAPPED_BY_PROVIDER_NAMES: Set<String> = setOf(
            OneToOne::class.java.name,
            OneToMany::class.java.name,
            ManyToMany::class.java.name
        )

        @JvmStatic
        fun newBuilder(
            isKotlinType: Boolean,
            typeText: String,
            typeAnnotationType: Class<out Annotation>?,
            propText: String,
            elementText: String,
            elementAnnotationType: Class<out Annotation>?,
            isList: Boolean,
            explicitNullable: Boolean?,
            exceptionCreator: Function<String, RuntimeException>
        ): Builder = Builder(
            isKotlinType,
            typeText,
            typeAnnotationType,
            propText,
            elementText,
            elementAnnotationType,
            isList,
            explicitNullable,
            exceptionCreator
        )
    }
}
