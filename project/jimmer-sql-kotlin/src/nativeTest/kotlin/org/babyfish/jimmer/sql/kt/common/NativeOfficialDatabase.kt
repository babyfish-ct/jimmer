package org.babyfish.jimmer.sql.kt.common

internal object NativeOfficialDatabase {

    val statements: List<String> = SCHEMA
        .split(';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    private const val SCHEMA = """
        drop table if exists book_author_mapping;
        drop table if exists book;
        drop table if exists author;
        drop table if exists book_store;
        drop table if exists primitive;
        drop table if exists transform;
        drop table if exists machine;
        drop table if exists single_client_project_participant_mapping;
        drop table if exists single_client_project;
        drop table if exists k_enum_client;
        drop table if exists client;
        drop table if exists ms_product;
        drop table if exists ms_order_item_product_mapping;
        drop table if exists ms_order_item;
        drop table if exists ms_order;
        drop table if exists tree_node;
        drop table if exists permission;
        drop table if exists role;
        drop table if exists joined_inst_person;
        drop table if exists joined_inst_organization;
        drop table if exists joined_inst_client;
        drop table if exists joined_org_project;
        drop table if exists joined_client_project;
        drop table if exists joined_person;
        drop table if exists joined_organization;
        drop table if exists joined_client;
        create table book_store(
            id integer not null primary key,
            name varchar(50) not null unique,
            version int not null,
            website varchar(100)
        );
        create table book(
            id integer primary key autoincrement not null,
            name varchar(50) not null,
            edition integer not null,
            price numeric(10, 2) not null,
            store_id bigint,
            unique(name, edition),
            foreign key(store_id) references book_store(id)
        );
        create index idx_book_name_asc on book(name asc, id asc);
        create index idx_book_name_desc on book(name desc, id asc);
        create table author(
            id integer primary key autoincrement not null,
            first_name varchar(25) not null,
            last_name varchar(25) not null,
            gender varchar(6) not null,
            unique(first_name, last_name)
        );
        create table book_author_mapping(
            book_id bigint not null,
            author_id bigint not null,
            primary key(book_id, author_id),
            foreign key(book_id) references book(id) on delete cascade,
            foreign key(author_id) references author(id) on delete cascade
        );
        create table transform(
            id bigint not null primary key,
            `left` bigint not null,
            top bigint not null,
            `right` bigint not null,
            bottom bigint not null,
            target_left bigint not null,
            target_top bigint not null,
            target_right bigint not null,
            target_bottom bigint not null
        );
        create table machine(
            id bigint not null primary key,
            host varchar(20) not null,
            port int not null,
            factory_map varchar(200),
            patent_map varchar(200)
        );
        create table role(
            id bigint not null primary key,
            name varchar(50) not null,
            deleted boolean not null,
            created_time timestamp not null,
            modified_time timestamp not null
        );
        create table permission(
            id bigint not null primary key,
            name varchar(50) not null,
            role_id bigint not null,
            deleted boolean not null,
            created_time timestamp not null,
            modified_time timestamp not null,
            foreign key(role_id) references role(id)
        );
        create table ms_order(
            id bigint not null primary key,
            name varchar(50) not null
        );
        create table ms_order_item(
            id bigint not null primary key,
            name varchar(50) not null,
            order_id bigint,
            foreign key(order_id) references ms_order(id)
        );
        create table ms_order_item_product_mapping(
            order_item_id bigint not null,
            product_id bigint not null,
            primary key(order_item_id, product_id)
        );
        create table ms_product(
            id bigint not null primary key,
            name varchar(50) not null
        );
        create table tree_node(
            node_id bigint not null primary key,
            name varchar(20) not null,
            parent_id bigint,
            unique(parent_id, name),
            foreign key(parent_id) references tree_node(node_id)
        );
        create table joined_client(
            id bigint not null primary key,
            client_type varchar(31) not null,
            name varchar(50) not null
        );
        create table joined_organization(
            id bigint not null primary key,
            tax_code varchar(50) not null,
            foreign key(id) references joined_client(id)
        );
        create table joined_person(
            id bigint not null primary key,
            first_name varchar(50) not null,
            last_name varchar(50) not null,
            foreign key(id) references joined_client(id)
        );
        create table joined_inst_client(
            id bigint not null primary key,
            client_type varchar(31) not null,
            name varchar(50) not null
        );
        create table joined_inst_organization(
            id bigint not null primary key,
            tax_code varchar(50) not null,
            foreign key(id) references joined_inst_client(id)
        );
        create table joined_inst_person(
            id bigint not null primary key,
            first_name varchar(50) not null,
            last_name varchar(50) not null,
            foreign key(id) references joined_inst_client(id)
        );
        create table joined_client_project(
            id bigint not null primary key,
            name varchar(50) not null,
            client_id bigint,
            foreign key(client_id) references joined_client(id)
        );
        create table joined_org_project(
            id bigint not null primary key,
            name varchar(50) not null,
            organization_id bigint,
            foreign key(organization_id) references joined_client(id)
        );
        create table client(
            id bigint not null primary key,
            client_type varchar(31) not null,
            name varchar(50) not null,
            tax_code varchar(50),
            first_name varchar(50),
            last_name varchar(50)
        );
        create table k_enum_client(
            id bigint not null primary key,
            client_type varchar(31) not null,
            name varchar(50),
            first_name varchar(50)
        );
        create table single_client_project(
            id bigint not null primary key,
            name varchar(50) not null,
            client_id bigint,
            foreign key(client_id) references client(id)
        );
        create table single_client_project_participant_mapping(
            project_id bigint not null,
            client_id bigint not null,
            primary key(project_id, client_id),
            foreign key(project_id) references single_client_project(id),
            foreign key(client_id) references client(id) on delete cascade
        );
        create table primitive(
            id bigint not null primary key,
            boolean_value boolean not null,
            boolean_ref boolean null,
            char_value char(1) not null,
            char_ref char(1) null,
            byte_value tinyint not null,
            byte_ref tinyint null,
            short_value smallint not null,
            short_ref smallint null,
            int_value int not null,
            int_ref int null,
            long_value bigint not null,
            long_ref bigint null,
            float_value float not null,
            float_ref float null,
            double_value double not null,
            double_ref double null
        );
        insert into book_store(id, name, version) values
            (1, 'O''REILLY', 0),
            (2, 'MANNING', 0);
        insert into book(id, name, edition, price, store_id) values
            (1, 'Learning GraphQL', 1, 50, 1),
            (2, 'Learning GraphQL', 2, 55, 1),
            (3, 'Learning GraphQL', 3, 51, 1),
            (4, 'Effective TypeScript', 1, 73, 1),
            (5, 'Effective TypeScript', 2, 69, 1),
            (6, 'Effective TypeScript', 3, 88, 1),
            (7, 'Programming TypeScript', 1, 47.5, 1),
            (8, 'Programming TypeScript', 2, 45, 1),
            (9, 'Programming TypeScript', 3, 48, 1),
            (10, 'GraphQL in Action', 1, 80, 2),
            (11, 'GraphQL in Action', 2, 81, 2),
            (12, 'GraphQL in Action', 3, 80, 2);
        insert into author(id, first_name, last_name, gender) values
            (1, 'Eve', 'Procello', 'F'),
            (2, 'Alex', 'Banks', 'M'),
            (3, 'Dan', 'Vanderkam', 'M'),
            (4, 'Boris', 'Cherny', 'M'),
            (5, 'Samer', 'Buna', 'M');
        insert into book_author_mapping(book_id, author_id) values
            (1, 1), (2, 1), (3, 1),
            (1, 2), (2, 2), (3, 2),
            (4, 3), (5, 3), (6, 3),
            (7, 4), (8, 4), (9, 4),
            (10, 5), (11, 5), (12, 5);
        insert into role(id, name, deleted, created_time, modified_time) values
            (100, 'r_1', false, '2022-10-03T00:00:00', '2022-10-03T00:10:00'),
            (200, 'r_2', true, '2022-10-03T00:00:00', '2022-10-03T00:10:00');
        insert into permission(id, name, role_id, deleted, created_time, modified_time) values
            (1000, 'p_1', 100, false, '2022-10-03T00:00:00', '2022-10-03T00:10:00'),
            (2000, 'p_2', 100, true, '2022-10-03T00:00:00', '2022-10-03T00:10:00'),
            (3000, 'p_3', 200, false, '2022-10-03T00:00:00', '2022-10-03T00:10:00'),
            (4000, 'p_4', 200, true, '2022-10-03T00:00:00', '2022-10-03T00:10:00');
        insert into ms_order(id, name) values (1, 'ms-order-1');
        insert into ms_order(id, name) values (2, 'ms-order-2');
        insert into ms_order_item(id, name, order_id) values (1, 'ms-order-1.item-1', 1);
        insert into ms_order_item(id, name, order_id) values (2, 'ms-order-1.item-2', 1);
        insert into ms_order_item(id, name, order_id) values (3, 'ms-order-2.item-1', 2);
        insert into ms_order_item(id, name, order_id) values (4, 'ms-order-2.item-2', 2);
        insert into ms_order_item(id, name, order_id) values (999, 'ms-order-X.item-X', 999);
        insert into ms_product(id, name) values (1, 'ms-product-1');
        insert into ms_product(id, name) values (2, 'ms-product-2');
        insert into ms_product(id, name) values (3, 'ms-product-3');
        insert into ms_order_item_product_mapping(order_item_id, product_id) values (1, 1);
        insert into ms_order_item_product_mapping(order_item_id, product_id) values (1, 2);
        insert into ms_order_item_product_mapping(order_item_id, product_id) values (2, 2);
        insert into ms_order_item_product_mapping(order_item_id, product_id) values (2, 3);
        insert into ms_order_item_product_mapping(order_item_id, product_id) values (3, 1);
        insert into ms_order_item_product_mapping(order_item_id, product_id) values (3, 3);
        insert into ms_order_item_product_mapping(order_item_id, product_id) values (4, 1);
        insert into ms_order_item_product_mapping(order_item_id, product_id) values (4, 2);
        insert into ms_order_item_product_mapping(order_item_id, product_id) values (4, 3);
        insert into tree_node(node_id, name, parent_id) values (1, 'Home', null);
        insert into tree_node(node_id, name, parent_id) values (2, 'Food', 1);
        insert into tree_node(node_id, name, parent_id) values (3, 'Drinks', 2);
        insert into tree_node(node_id, name, parent_id) values (4, 'Coca Cola', 3);
        insert into tree_node(node_id, name, parent_id) values (5, 'Fanta', 3);
        insert into tree_node(node_id, name, parent_id) values (6, 'Bread', 2);
        insert into tree_node(node_id, name, parent_id) values (7, 'Baguette', 6);
        insert into tree_node(node_id, name, parent_id) values (8, 'Ciabatta', 6);
        insert into tree_node(node_id, name, parent_id) values (9, 'Clothing', 1);
        insert into tree_node(node_id, name, parent_id) values (10, 'Woman', 9);
        insert into tree_node(node_id, name, parent_id) values (11, 'Casual wear', 10);
        insert into tree_node(node_id, name, parent_id) values (12, 'Dress', 11);
        insert into tree_node(node_id, name, parent_id) values (13, 'Miniskirt', 11);
        insert into tree_node(node_id, name, parent_id) values (14, 'Jeans', 11);
        insert into tree_node(node_id, name, parent_id) values (15, 'Formal wear', 10);
        insert into tree_node(node_id, name, parent_id) values (16, 'Suit', 15);
        insert into tree_node(node_id, name, parent_id) values (17, 'Shirt', 15);
        insert into tree_node(node_id, name, parent_id) values (18, 'Man', 9);
        insert into tree_node(node_id, name, parent_id) values (19, 'Casual wear', 18);
        insert into tree_node(node_id, name, parent_id) values (20, 'Jacket', 19);
        insert into tree_node(node_id, name, parent_id) values (21, 'Jeans', 19);
        insert into tree_node(node_id, name, parent_id) values (22, 'Formal wear', 18);
        insert into tree_node(node_id, name, parent_id) values (23, 'Suit', 22);
        insert into tree_node(node_id, name, parent_id) values (24, 'Shirt', 22);
        insert into joined_client(id, client_type, name) values (200, 'ORG', 'Globex');
        insert into joined_organization(id, tax_code) values (200, 'GLOBEX-001');
        insert into joined_client(id, client_type, name) values (202, 'ORG', 'Initech');
        insert into joined_organization(id, tax_code) values (202, 'INI-001');
        insert into joined_client(id, client_type, name) values (201, 'KPerson', 'Alice');
        insert into joined_person(id, first_name, last_name) values (201, 'Alice', 'Smith');
        insert into joined_client_project(id, name, client_id) values (2000, 'Joined root project', 200);
        insert into joined_client_project(id, name, client_id) values (2002, 'Joined person project', 201);
        insert into joined_org_project(id, name, organization_id) values (2001, 'Joined organization project', 200);
        insert into joined_inst_client(id, client_type, name) values (600, 'CLIENT', 'Joined Root');
        insert into joined_inst_client(id, client_type, name) values (601, 'ORG', 'Joined Inst Org');
        insert into joined_inst_organization(id, tax_code) values (601, 'J-ORG-001');
        insert into joined_inst_client(id, client_type, name) values (602, 'KPerson', 'Joined Inst Person');
        insert into joined_inst_person(id, first_name, last_name) values (602, 'Joined', 'Person');
        insert into client(id, client_type, name, tax_code) values (100, 'ORG', 'Acme', 'ACME-001');
        insert into client(id, client_type, name, tax_code) values (102, 'ORG', 'Umbrella', 'UMB-001');
        insert into client(id, client_type, name, first_name, last_name) values (101, 'KPerson', 'Bob', 'Bob', 'Brown');
        insert into k_enum_client(id, client_type, name) values (110, 'ORG', 'Enum Acme');
        insert into k_enum_client(id, client_type, name) values (111, 'CLIENT', 'Enum Root');
        insert into single_client_project(id, name, client_id) values (1000, 'Single root project', 100);
        insert into single_client_project(id, name, client_id) values (1002, 'Single person project', 101);
        insert into single_client_project_participant_mapping(project_id, client_id) values (1000, 100);
        insert into single_client_project_participant_mapping(project_id, client_id) values (1000, 101);
        insert into transform(
            id, `left`, top, `right`, bottom,
            target_left, target_top, target_right, target_bottom
        ) values (1, 100, 120, 400, 320, 800, 600, 1400, 1000);
        insert into machine(id, host, port, factory_map, patent_map) values (
            1,
            'localhost',
            8080,
            '{"f-1":"factory-1","f-2":"factory-2"}',
            '{"p-1":"patent-1","p-2":"patent-2"}'
        );
        insert into primitive(
            id,
            boolean_value, boolean_ref,
            char_value, char_ref,
            byte_value, byte_ref,
            short_value, short_ref,
            int_value, int_ref,
            long_value, long_ref,
            float_value, float_ref,
            double_value, double_ref
        ) values
            (1, true, true, 'X', 'X', 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8),
            (2, true, null, 'X', null, 3, null, 4, null, 5, null, 6, null, 7, null, 8, null);
        update sqlite_sequence set seq = 99 where name = 'book';
        update sqlite_sequence set seq = 99 where name = 'author';
    """
}
