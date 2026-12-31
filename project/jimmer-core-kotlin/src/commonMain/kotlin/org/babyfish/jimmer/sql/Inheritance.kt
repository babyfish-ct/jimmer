package org.babyfish.jimmer.sql

@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class Inheritance(
    val strategy: InheritanceType = InheritanceType.SINGLE_TABLE,
    val joinedTableDissociateAction: JoinedTableDissociateAction = JoinedTableDissociateAction.DELETE
)
