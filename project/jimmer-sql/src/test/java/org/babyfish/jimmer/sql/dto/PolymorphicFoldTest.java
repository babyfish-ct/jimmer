package org.babyfish.jimmer.sql.dto;

import org.babyfish.jimmer.sql.common.AbstractQueryTest;
import org.babyfish.jimmer.sql.model.inheritance.joinedtable.*;
import org.babyfish.jimmer.sql.model.inheritance.joinedtable.dto.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class PolymorphicFoldTest extends AbstractQueryTest {

    @Test
    public void defaultInputBranchResolvesDiscriminator() {
        Person person = PersonDraft.$.produce(draft -> {
            draft.setId(11L);
            draft.setName("Person");
            org.babyfish.jimmer.DraftObjects.set(draft, "type", "Person");
        });
        ClientDefaultFoldInput input = new ClientDefaultFoldInput(person);
        assertInstanceOf(ClientDefaultFoldInput.TargetOf_details.Default.class, input.getDetails());
        assertInstanceOf(Person.class, input.toEntity());
        assertEquals("Person", input.toEntity().name());
    }

    @Test
    public void typedInputBranchRejectsMismatchedDiscriminator() {
        Organization organization = OrganizationDraft.$.produce(draft -> {
            draft.setId(10L);
            draft.setName("Org");
            draft.setTaxCode("TAX");
            org.babyfish.jimmer.DraftObjects.set(draft, "type", "ORG");
        });
        ClientDefaultFoldInput input = new ClientDefaultFoldInput(organization);
        ((ClientDefaultFoldInput.TargetOf_details.Organization) input.getDetails()).setType("Person");
        assertThrows(IllegalArgumentException.class, input::toEntity);
    }

    @Test
    public void fetcherMergesFieldsFromMultipleFolds() {
        jdbc(con -> {
            ClientTwoFoldsView view = getSqlClient().getEntities().forConnection(con).findById(ClientTwoFoldsView.class, 200L);
            assertNotNull(view);
            Organization org = (Organization) view.toEntity();
            assertEquals("GLOBEX-001", org.taxCode());
            assertEquals("Globex", org.name());
            assertEquals(1, getExecutions().size());
        });
    }

    @Test
    public void fetchAndRoundTrip() {
        ClientTable table = ClientTable.$;
        executeAndExpect(
                getSqlClient().createQuery(table).orderBy(table.id()).select(table.fetch(ClientFoldView.class)),
                ctx -> {
                    ctx.sql(
                            "select tb_1_.ID, tb_1_.CLIENT_TYPE, tb_1_.NAME, tb_2_.TAX_CODE, " +
                                    "tb_3_.FIRST_NAME, tb_3_.LAST_NAME from JOINED_CLIENT tb_1_ " +
                                    "left join JOINED_ORGANIZATION tb_2_ on tb_1_.ID = tb_2_.ID and tb_1_.CLIENT_TYPE = ? " +
                                    "left join JOINED_PERSON tb_3_ on tb_1_.ID = tb_3_.ID and tb_1_.CLIENT_TYPE = ? order by tb_1_.ID asc"
                    ).variables("ORG", "Person");
                    ctx.rows(rows -> {
                        assertEquals(3, rows.size());
                        ClientFoldView org = rows.get(0);
                        assertInstanceOf(ClientFoldView.TargetOf_details.Organization.class, org.getDetails());
                        assertEquals("GLOBEX-001", ((Organization) org.toEntity()).taxCode());
                        assertEquals("Globex", org.toEntity().name());
                        ClientFoldView person = rows.get(1);
                        assertInstanceOf(ClientFoldView.TargetOf_details.Person.class, person.getDetails());
                        assertEquals("Smith", ((Person) person.toEntity()).lastName());
                    });
                }
        );
    }

    @Test
    public void inputSupportsIdOverride() {
        ClientFoldInput input = new ClientFoldInput(organization());
        Organization result = (Organization) input.toEntityById(900L);
        assertEquals(900L, result.id());
        assertEquals("TAX", result.taxCode());
        assertEquals("Org", result.name());
    }

    @Test
    public void nestedAndNullableFold() {
        ClientNestedFoldView view = new ClientNestedFoldView(organization());
        assertEquals("TAX", ((Organization) view.toEntity()).taxCode());
        assertEquals("Org", view.toEntity().name());
    }

    @Test
    public void multipleFoldsAgreeOnSubtype() {
        ClientTwoFoldsView view = new ClientTwoFoldsView(organization());
        Organization result = (Organization) view.toEntity();
        assertEquals("TAX", result.taxCode());
        assertEquals("Org", result.name());
        assertEquals(10L, result.id());
    }

    @Test
    public void conflictingFoldsAreRejected() {
        ClientTwoFoldsView view = new ClientTwoFoldsView(organization());
        ClientTwoFoldsView other = new ClientTwoFoldsView(PersonDraft.$.produce(draft -> {
            draft.setId(11L);
            draft.setFirstName("First");
            draft.setLastName("Last");
        }));
        view.setSecond(other.getSecond());
        assertThrows(IllegalArgumentException.class, view::toEntity);
    }

    private static Organization organization() {
        return OrganizationDraft.$.produce(draft -> {
            draft.setId(10L);
            draft.setName("Org");
            draft.setTaxCode("TAX");
        });
    }
}
