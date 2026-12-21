package org.babyfish.jimmer.sql.model.inheritance.logical.joinedtable;

import org.babyfish.jimmer.sql.*;

@Entity
@Table(name = "LOGICAL_JOINED_ORG_PROJECT")
public interface OrganizationProject {

    @Id
    long id();

    String name();

    @ManyToOne
    @OnDissociate(DissociateAction.LAX)
    Organization organization();
}
