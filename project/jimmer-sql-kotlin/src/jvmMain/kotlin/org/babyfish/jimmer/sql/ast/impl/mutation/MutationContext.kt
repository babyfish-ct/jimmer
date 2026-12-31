package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.MappedId
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.*
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.exception.SaveException
import org.babyfish.jimmer.sql.runtime.MutationPath

open class MutationContext(
    @JvmField val path: MutationPath
) {

    open fun throwOptimisticLockError(row: ImmutableSpi) {
        throw SaveException.OptimisticLockError(
            path,
            "Cannot update the entity whose type is \"" +
                path.type +
                "\" and id is \"" +
                row.__get(path.type.idProp!!.id) +
                "\" because of optimistic lock error"
        )
    }

    open fun throwReadonlyMiddleTable() {
        throw SaveException.ReadonlyMiddleTable(
            path,
            "The property \"" +
                path.prop +
                "\" which is based on readonly middle table cannot be saved"
        )
    }

    open fun throwReversedRemoteAssociation() {
        throw SaveException.ReversedRemoteAssociation(
            path,
            "The property \"" +
                path.prop +
                "\" which is reversed(with `mappedBy`) remote(across different microservices) association " +
                "cannot be supported by save command"
        )
    }

    open fun throwUnstructuredAssociation() {
        throw SaveException.UnstructuredAssociation(
            path,
            "The property \"" +
                path.prop +
                "\" which is unstructured association(decorated by @" +
                JoinSql::class.java.name +
                ") " +
                "cannot be supported by save command"
        )
    }

    open fun throwNoIdGenerator() {
        throw SaveException.NoIdGenerator(
            path,
            "Cannot save \"" +
                path.type + "\" " +
                "without id because id generator is not specified"
        )
    }

    open fun throwIllegalGeneratedId(id: Any?) {
        throw SaveException.IllegalGeneratedId(
            path,
            "The generated id \"" +
                id +
                "\" does not match the id property \"" +
                path.type.idProp!! +
                "\""
        )
    }

    open fun throwIllegalInterceptorBehavior(
        changedIdKeyOrProp: ImmutableProp
    ) {
        throw SaveException.IllegalIdGenerator(
            path,
            "The implementation of \"" +
                DraftPreProcessor::class.java.name +
                "\" or \"" +
                DraftInterceptor::class.java.name +
                "\" cannot modify or unload the loaded " +
                (if (changedIdKeyOrProp.isId) "id" else "key") +
                "property \"" +
                changedIdKeyOrProp +
                "\" of the draft object in the method `beforeSave`"
        )
    }

    open fun throwNeitherIdNorKey(type: ImmutableType, keyProps: Set<ImmutableProp>) {
        val prop = path.prop
        val builder = StringBuilder()
        builder.append("Cannot save illegal entity object whose type is \"")
            .append(type)
            .append("\", entity with neither id nor key cannot be accepted. ")
            .append("There are 3 ways to fix this problem: ")
            .append("1. Specify the id property \"")
            .append(type.idProp!!.name)
            .append("\" for save objects")
        if (keyProps.isEmpty()) {
            builder.append("; 2. Use the annotation \"")
                .append(Key::class.java.name)
                .append("\" to decorate some scalar or foreign key properties in entity type, ")
                .append("or call \"setKeyProps\" of the save command, ")
                .append("to specify the key properties of \"")
                .append(type)
                .append("\", and finally specified the values of key properties of saved objects")
        } else {
            val keyNames = keyProps.joinToString(", ") { it.name }
            builder.append("; 2. Specify the value key properties \"")
                .append(keyNames)
                .append("\" for saved objects")
        }
        if (prop == null) {
            builder.append("; 3. Specify the aggregate-root save mode of the save command to \"")
                .append(SaveMode.INSERT_ONLY.name)
                .append("(function changed)\", ")
                .append(SaveMode.INSERT_IF_ABSENT.name)
                .append("(function changed)\" or \"")
                .append(SaveMode.NON_IDEMPOTENT_UPSERT.name)
                .append("\"")
                .append(
                    " (At this point, you should be looking for functionality similar to " +
                        "JPA's `merge` or Hibernate's `saveOrUpdate` method)"
                )
        } else {
            builder.append("; 3. Specify the associated save mode of the association \"")
                .append(prop)
                .append("\" to \"")
                .append(AssociatedSaveMode.APPEND.name)
                .append("(function changed)\", \"")
                .append(AssociatedSaveMode.APPEND_IF_ABSENT.name)
                .append("(function changed)\" or \"")
                .append(AssociatedSaveMode.VIOLENTLY_REPLACE.name)
                .append("(low performance)\"")
                .append(
                    " (At this point, you should be searching for an equivalent " +
                        "association replacement feature in JPA/Hibernate)"
                )
        }
        throw SaveException.NeitherIdNorKey(
            path,
            builder.toString()
        )
    }

    open fun throwNoKey(spi: ImmutableSpi, unloadedKeyProp: ImmutableProp) {
        throw SaveException.NoKeyProp(
            path,
            "Cannot save illegal entity object " +
                spi +
                " whose type is \"" +
                spi.__type() +
                "\", the key property \"" +
                unloadedKeyProp +
                "\" of object without id must be specified when " +
                "some other key properties has been specified"
        )
    }

    open fun throwFailedRemoteValidation() {
        throw SaveException.FailedRemoteValidation(
            path,
            "Cannot validate the id-only associated objects of remote association \"" +
                path.prop +
                "\""
        )
    }

    open fun throwLongRemoteAssociation() {
        throw SaveException.LongRemoteAssociation(
            path,
            "The property \"" +
                path.prop +
                "\" is remote(across different microservices) association, " +
                "but it has associated object which is not id-only"
        )
    }

    open fun throwNullTarget() {
        throw SaveException.NullTarget(
            path,
            "The association \"" +
                path.prop +
                "\" cannot be null, because that association is decorated by \"@" +
                (if (path.prop!!.getAnnotation(ManyToOne::class.java) != null) ManyToOne::class.java else OneToOne::class.java).name +
                "\" whose `inputNotNull` is true"
        )
    }

    open fun throwIllegalIdGenerator(message: String) {
        throw SaveException.IllegalIdGenerator(path, message)
    }

    open fun throwCannotDissociateTarget() {
        val backProp = if (path.backProp != null) path.backProp else path.prop!!.mappedBy
        throw SaveException.CannotDissociateTarget(
            path,
            "Cannot dissociate child objects because the dissociation action of the many-to-one property \"" +
                backProp +
                "\" is not configured as \"set null\" or \"cascade\". " +
                "There are two ways to resolve this issue: Decorate the many-to-one property \"" +
                backProp +
                "\" by @" +
                OnDissociate::class.java.name +
                " whose argument is `DissociateAction.SET_NULL` or `DissociateAction.DELETE`" +
                ", or use save command's runtime configuration to override it"
        )
    }

    open fun throwTargetIsNotTransferable(entity: ImmutableSpi) {
        throw SaveException.TargetIsNotTransferable(
            path,
            "Can the move the child object whose type is \"" +
                entity.__type() +
                "\" and id is \"" +
                entity.__get(entity.__type().idProp!!.id) +
                "\" to " +
                "another parent object because the property \"" +
                path.prop +
                "\" does not support target transfer"
        )
    }

    open fun throwIncompleteProperty(prop: ImmutableProp, catalog: String) {
        throw SaveException.IncompleteProperty(
            path,
            "The value of the property \"" +
                prop +
                "\" is illegal, the " +
                catalog +
                " is embeddable type but the its value is incomplete"
        )
    }

    open fun createInconsistentMappedId(mappedId: MappedId, reason: String): SaveException.InconsistentMappedId {
        return SaveException.InconsistentMappedId(
            path,
            "The property \"" +
                mappedId.prop +
                "\" decorated by @MapsId is inconsistent, " +
                reason,
            mappedId.prop
        )
    }

    open fun throwUnloadedFrozenBackReference(backReferenceProp: ImmutableProp) {
        throw SaveException.UnloadedFrozenBackReference(
            path,
            "The back reference property \"" +
                backReferenceProp +
                "\" of existing is cannot be unloaded by DraftHandler/DraftInterceptor, " +
                "it must be loaded so that its old value and new value can be compared " +
                "because the property \"" +
                path.prop +
                "\" does not support target transfer",
            backReferenceProp
        )
    }

    open fun createConflictId(idProp: ImmutableProp, id: Any?): SaveException.NotUnique {
        return SaveException.NotUnique(
            path,
            "Cannot save the entity, the value of the id property \"" +
                idProp +
                "\" is \"" +
                id +
                "\" which already exists",
            java.util.Collections.singleton(idProp),
            id
        )
    }

    open fun createConflictKey(keyProps: Set<ImmutableProp>, key: Any?): SaveException.NotUnique {
        return SaveException.NotUnique(
            path,
            "Cannot save the entity, the value of the key " +
                (if (keyProps.size == 1) "property" else "properties") +
                " \"" +
                keyProps +
                "\" " +
                (if (keyProps.size == 1) "is" else "are") +
                " \"" +
                key +
                "\" which already exists",
            java.util.Collections.unmodifiableSet(keyProps),
            key
        )
    }

    open fun createIllegalTargetId(targetIds: Collection<*>): SaveException.IllegalTargetId {
        return createIllegalTargetId(path, targetIds)
    }

    companion object {

        @JvmStatic
        fun createIllegalTargetId(
            path: MutationPath,
            targetIds: Collection<*>
        ): SaveException.IllegalTargetId {
            val prop = path.prop!!
            if (targetIds.size == 1) {
                return SaveException.IllegalTargetId(
                    path,
                    "Cannot save the entity, the associated id of the reference property \"" +
                        prop +
                        "\" is \"" +
                        targetIds.iterator().next() +
                        "\" but there is no corresponding associated object in the database",
                    prop,
                    targetIds
                )
            }
            return SaveException.IllegalTargetId(
                path,
                "Cannot save the entity, the associated ids of the reference property \"" +
                    prop +
                    "\" are \"" +
                    targetIds +
                    "\" but there are no corresponding associated objects in the database",
                prop,
                targetIds
            )
        }
    }
}
