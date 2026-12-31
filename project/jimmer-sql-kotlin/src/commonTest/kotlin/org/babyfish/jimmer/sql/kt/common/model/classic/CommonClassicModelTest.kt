package org.babyfish.jimmer.sql.kt.common.model.classic

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.AuthorDetailView
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.AuthorView
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.BookInput
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.BookNullableIdInput
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.BookStoreView
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.BookStoreWithFilterView
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.BookWithReusableAssociationsSpecification
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.BookView
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.BookWithAuthorsView
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.DynamicBookInput
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.DynamicBookStoreInput
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.ReusableAuthorInput
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.ReusableAuthorSpecification
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.ReusableAuthorView
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.ReusableBookStoreInput
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.ReusableBookStoreSpecification
import org.babyfish.jimmer.sql.kt.common.model.classic.dto.ReusableBookStoreView
import org.babyfish.jimmer.sql.kt.fetcher.newFetcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private fun author(
    id: Long = 1L,
    firstName: String = "Alex",
    lastName: String = "Banks",
    gender: Gender = Gender.MALE
): Author = new(Author::class).by {
    this.id = id
    this.firstName = firstName
    this.lastName = lastName
    this.fullNameLength = 10
    this.fullName2 = "$firstName $lastName"
    this.gender = gender
}

private fun store(
    id: Long = 10L,
    name: String = "O'REILLY",
    version: Int = 1,
    website: String? = "https://example.com"
): BookStore = new(BookStore::class).by {
    this.id = id
    this.name = name
    this.version = version
    this.website = website
}

private fun book(
    id: Long = 100L,
    name: String = "SQL in Action",
    edition: Int = 2,
    price: Double = 49.9,
    store: BookStore? = store(),
    authors: List<Author> = listOf(author())
): Book = new(Book::class).by {
    this.id = id
    this.name = name
    this.edition = edition
    this.price = price
    this.store = store
    this.authors = authors
}

class CommonClassicModelTest {

    @Test
    fun testAuthorEntityAndFormulaGetters() {
        val author = author()
        assertEquals(1L, author.id)
        assertEquals("Alex", author.firstName)
        assertEquals("Banks", author.lastName)
        assertEquals("Alex Banks", author.fullName)
        assertEquals(10, author.fullNameLength)
        assertEquals("Alex Banks", author.fullName2)
        assertEquals(Gender.MALE, author.gender)
        val type = (author as ImmutableSpi).__type()
        assertEquals(setOf("id", "firstName", "lastName", "fullName", "fullNameLength", "fullName2", "gender", "books"), type.props.keys)
        assertEquals(ImmutablePropCategory.SCALAR, type.getProp("fullName").category)
        assertEquals(ImmutablePropCategory.SCALAR, type.getProp("fullNameLength").category)
        assertEquals(ImmutablePropCategory.SCALAR, type.getProp("fullName2").category)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, type.getProp("books").category)
    }

    @Test
    fun testAuthorFetcherAndProps() {
        val type = (author() as ImmutableSpi).__type()
        assertSame(type, AuthorProps.FULL_NAME.unwrap().declaringType)
        assertEquals("fullName", AuthorProps.FULL_NAME.unwrap().name)
        assertEquals("fullNameLength", AuthorProps.FULL_NAME_LENGTH.unwrap().name)
        assertEquals("fullName2", AuthorProps.FULL_NAME2.unwrap().name)
        assertSame(type.getProp("books").targetType, AuthorProps.BOOKS.unwrap().targetType)
        val fetcher: Fetcher<Author> = newFetcher(Author::class).by {
            firstName()
            lastName()
            fullName()
            fullNameLength()
            fullName2()
            gender()
            books {
                name()
            }
        }
        assertEquals(setOf("firstName", "lastName", "fullName", "fullNameLength", "fullName2", "gender", "books"), fetcher.fieldMap.keys - "id")
        assertNotNull(fetcher.fieldMap.getValue("books").childFetcher)
    }

    @Test
    fun testBookAndBookStoreMetadata() {
        val book = book()
        val store = book.store!!
        assertEquals(100L, book.id)
        assertEquals("SQL in Action", book.name)
        assertEquals(2, book.edition)
        assertEquals(49.9, book.price)
        assertSame(store, book.store)
        assertEquals(1, book.authors.size)
        assertEquals("O'REILLY", store.name)
        assertEquals(1, store.version)
        assertEquals("https://example.com", store.website)
        val bookType = (book as ImmutableSpi).__type()
        val storeType = (store as ImmutableSpi).__type()
        assertEquals(setOf("id", "name", "edition", "price", "store", "authors", "storeId"), bookType.props.keys)
        assertEquals(setOf("id", "name", "version", "website", "books"), storeType.props.keys)
        assertEquals("version", storeType.versionProp?.name)
        assertEquals(ImmutablePropCategory.REFERENCE, bookType.getProp("store").category)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, bookType.getProp("authors").category)
        assertEquals(ImmutablePropCategory.SCALAR, bookType.getProp("storeId").category)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, storeType.getProp("books").category)
        assertEquals("store", storeType.getProp("books").mappedBy?.name)
    }

    @Test
    fun testBookPropsAndFetcher() {
        assertEquals(BookStoreProps.NAME.unwrap().declaringType, BookProps.STORE.unwrap().targetType)
        val fetcher = newFetcher(Book::class).by {
            name()
            edition()
            price()
            storeId()
            store {
                name()
            }
            authors {
                firstName()
                lastName()
            }
        }
        assertEquals(
            setOf("name", "edition", "price", "storeId", "store", "authors"),
            fetcher.fieldMap.keys - "id"
        )
        assertNotNull(fetcher.fieldMap.getValue("store").childFetcher)
        assertNotNull(fetcher.fieldMap.getValue("authors").childFetcher)
    }

    @Test
    fun testAuthorViewAndDetailDto() {
        val view = AuthorView(1L, "Alex", "Banks", "Alex Banks", "Alex Banks")
        assertEquals(1L, view.id)
        assertEquals("Alex Banks", view.fullName)
        assertEquals("Alex Banks", view.fullName2)
        val copy = view.copy(firstName = "A")
        assertEquals("A", copy.firstName)
        assertEquals("Alex", view.firstName)
        assertEquals(view, AuthorView(1L, "Alex", "Banks", "Alex Banks", "Alex Banks"))
        assertEquals(view.hashCode(), AuthorView(1L, "Alex", "Banks", "Alex Banks", "Alex Banks").hashCode())
        assertTrue(view.toString().contains("AuthorView("))
        val entity = view.toEntity()
        assertEquals(1L, entity.id)
        assertEquals("Alex", entity.firstName)
        assertEquals("Banks", entity.lastName)
        assertEquals("Alex Banks", entity.fullName)
        assertNotNull(AuthorView.METADATA)
        val converted = AuthorView(author())
        assertEquals("Alex Banks", converted.fullName)

        val detail = AuthorDetailView(2L, "Ada", "Lovelace", Gender.FEMALE, 11)
        assertEquals(Gender.FEMALE, detail.gender)
        assertEquals(11, detail.fullNameLength)
        val detailCopy = detail.copy(gender = Gender.MALE)
        assertEquals(Gender.MALE, detailCopy.gender)
        val detailEntity = detail.toEntity()
        assertEquals("Ada", detailEntity.firstName)
        assertEquals(Gender.FEMALE, detailEntity.gender)
        assertEquals(11, detailEntity.fullNameLength)
    }

    @Test
    fun testBookViewDtosAndConverter() {
        val book = book()
        val view = BookView(
            100L,
            "SQL in Action",
            2,
            49.9,
            BookView.TargetOf_store(10L, "O'REILLY")
        )
        assertEquals(10L, view.store?.id)
        assertEquals("O'REILLY", view.store?.name)
        val copy = view.copy(name = "copy")
        assertEquals("copy", copy.name)
        assertEquals("SQL in Action", view.name)
        assertEquals(view, BookView(100L, "SQL in Action", 2, 49.9, BookView.TargetOf_store(10L, "O'REILLY")))
        assertEquals(view.hashCode(), BookView(100L, "SQL in Action", 2, 49.9, BookView.TargetOf_store(10L, "O'REILLY")).hashCode())
        assertTrue(view.toString().contains("BookView("))
        val entity = view.toEntity()
        assertEquals(100L, entity.id)
        assertEquals("SQL in Action", entity.name)
        assertEquals(2, entity.edition)
        assertEquals(49.9, entity.price)
        assertEquals(10L, entity.store?.id)
        assertEquals("O'REILLY", entity.store?.name)
        assertNotNull(BookView.METADATA)
        val converted = BookView(book)
        assertEquals("SQL in Action", converted.name)
        assertEquals("O'REILLY", converted.store?.name)
    }

    @Test
    fun testBookWithAuthorsViewDto() {
        val view = BookWithAuthorsView(
            100L,
            "SQL in Action",
            listOf(
                BookWithAuthorsView.TargetOf_authors(1L, "Alex", "Banks"),
                BookWithAuthorsView.TargetOf_authors(2L, "Ada", "Lovelace")
            )
        )
        assertEquals(2, view.authors.size)
        assertEquals("Alex", view.authors[0].firstName)
        assertEquals("Lovelace", view.authors[1].lastName)
        val entity = view.toEntity()
        assertEquals(2, entity.authors.size)
        assertEquals(1L, entity.authors[0].id)
        assertEquals("Alex", entity.authors[0].firstName)
        assertEquals(2L, entity.authors[1].id)
        val converted = BookWithAuthorsView(book())
        assertEquals(1, converted.authors.size)
        assertEquals("Alex", converted.authors.single().firstName)
    }

    @Test
    fun testBookInputDtos() {
        val input = BookInput(
            id = 100L,
            name = "SQL in Action",
            edition = 2,
            price = 49.9,
            storeId = 10L,
            authorIds = listOf(1L, 2L)
        )
        assertEquals(10L, input.storeId)
        assertEquals(listOf(1L, 2L), input.authorIds)
        val copy = input.copy(name = "changed")
        assertEquals("changed", copy.name)
        assertEquals("SQL in Action", input.name)
        val entity = input.toEntity()
        assertEquals(100L, entity.id)
        assertEquals("SQL in Action", entity.name)
        assertEquals(10L, entity.store?.id)
        assertEquals(listOf(1L, 2L), entity.authors.map { it.id })

        val nullable = BookNullableIdInput(name = "n", edition = 1, price = 1.0, storeId = 11L)
        assertEquals(11L, nullable.storeId)
        assertEquals(11L, nullable.toEntity().store?.id)

        val dynamic = DynamicBookInput(name = "d", edition = 3, price = 2.0, storeId = 12L, authorIds = listOf(3L))
        assertTrue(dynamic.isNameLoaded)
        assertTrue(dynamic.isEditionLoaded)
        assertTrue(dynamic.isPriceLoaded)
        assertTrue(dynamic.isStoreIdLoaded)
        assertTrue(dynamic.isAuthorIdsLoaded)
        val dynamicEmpty = DynamicBookInput()
        assertFalse(dynamicEmpty.isNameLoaded)
        assertFalse(dynamicEmpty.isStoreIdLoaded)
        val dynamicEntity = dynamic.toEntity()
        assertEquals("d", dynamicEntity.name)
        assertEquals(12L, dynamicEntity.store?.id)
        assertEquals(listOf(3L), dynamicEntity.authors.map { it.id })
    }

    @Test
    fun testBookStoreViewAndInputDtos() {
        val store = store()
        val view = BookStoreView(
            10L,
            "O'REILLY",
            1,
            "https://example.com",
            listOf(BookStoreView.TargetOf_books(100L, "SQL in Action"))
        )
        assertEquals(1, view.books.size)
        assertEquals("SQL in Action", view.books[0].name)
        val copy = view.copy(name = "M")
        assertEquals("M", copy.name)
        assertEquals("O'REILLY", view.name)
        val entity = view.toEntity()
        assertEquals(10L, entity.id)
        assertEquals("O'REILLY", entity.name)
        assertEquals(100L, entity.books.single().id)
        val converted = BookStoreView(store.copyWithBooks())
        assertEquals("O'REILLY", converted.name)
        assertNotNull(BookStoreView.METADATA)

        val dynamic = DynamicBookStoreInput(name = "store", isWebsiteLoaded = true)
        assertTrue(dynamic.isNameLoaded)
        assertTrue(dynamic.isWebsiteLoaded)
        assertEquals(null, dynamic.website)
        assertFalse(DynamicBookStoreInput().isNameLoaded)
        assertEquals("store", dynamic.toEntity().name)
    }

    private fun BookStore.copyWithBooks(): BookStore = new(BookStore::class).by {
        id = this@copyWithBooks.id
        name = this@copyWithBooks.name
        version = this@copyWithBooks.version
        website = this@copyWithBooks.website
        books = listOf(new(Book::class).by {
            id = 100L
            name = "SQL in Action"
            edition = 2
            price = 49.9
        })
    }

    @Test
    fun testReusableClassicDtos() {
        val authorView = ReusableAuthorView(1L, "Alex", "Banks")
        assertEquals("Alex", authorView.firstName)
        assertEquals(1L, authorView.toEntity().id)
        val authorInput = ReusableAuthorInput(1L, "Alex", "Banks")
        assertEquals("Banks", authorInput.lastName)
        assertEquals("Alex", authorInput.toEntity().firstName)

        val storeView = ReusableBookStoreView(10L, "O'REILLY")
        assertEquals("O'REILLY", storeView.name)
        assertEquals(10L, storeView.toEntity().id)
        val storeInput = ReusableBookStoreInput(name = "M")
        assertEquals("store", storeInput.label)
        assertEquals("m", storeInput.copy(label = "m").label)
        assertEquals("M", storeInput.toEntity().name)
        val storeInputWithId = ReusableBookStoreInput(1L, "M", "lbl")
        assertEquals(1L, storeInputWithId.id)
        assertEquals("lbl", storeInputWithId.label)

        val authorFetcher = newFetcher(Author::class).by {
            firstName()
            lastName()
        }
        assertEquals(setOf("firstName", "lastName"), authorFetcher.fieldMap.keys - "id")
    }

    @Test
    fun testAdditionalClassicDtos() {
        val authorSpec = ReusableAuthorSpecification("Alex")
        assertEquals("Alex", authorSpec.name)
        assertEquals("copy", authorSpec.copy(name = "copy").name)
        assertEquals(authorSpec, ReusableAuthorSpecification("Alex"))
        assertTrue(authorSpec.toString().contains("ReusableAuthorSpecification("))

        val bookSpec = BookWithReusableAssociationsSpecification("SQL", 10.0)
        assertEquals("SQL", bookSpec.name)
        assertEquals(10.0, bookSpec.minPrice)
        assertEquals(20.0, bookSpec.copy(minPrice = 20.0).minPrice)
        assertEquals(bookSpec, BookWithReusableAssociationsSpecification("SQL", 10.0))

        val storeSpec = ReusableBookStoreSpecification("A", "Z")
        assertEquals("A", storeSpec.minName)
        assertEquals("Z", storeSpec.maxName)
        assertEquals("B", storeSpec.copy(minName = "B").minName)
        assertEquals(storeSpec, ReusableBookStoreSpecification("A", "Z"))

        val filterView = BookStoreWithFilterView(
            10L,
            "O'REILLY",
            listOf(BookStoreWithFilterView.TargetOf_books("SQL in Action"))
        )
        assertEquals("SQL in Action", filterView.books.single().name)
        val filterCopy = filterView.copy(name = "M")
        assertEquals("M", filterCopy.name)
        assertEquals("O'REILLY", filterView.name)
        val filterEntity = filterView.toEntity()
        assertEquals(10L, filterEntity.id)
        assertEquals("O'REILLY", filterEntity.name)
        assertEquals("SQL in Action", filterEntity.books.single().name)
        assertNotNull(BookStoreWithFilterView.METADATA)
    }

    @Test
    fun testBookStoreSpecificationShape() {
        val spec = org.babyfish.jimmer.sql.kt.common.model.classic.dto.BookStoreSpecification(
            name = "O'REILLY",
            isWebsiteNotNull = true
        )
        assertEquals("O'REILLY", spec.name)
        assertEquals(true, spec.isWebsiteNotNull)
        assertEquals(false, spec.isWebsiteNull)
        assertEquals("copy", spec.copy(name = "copy").name)
        assertNotNull(spec.toString())
    }
}
