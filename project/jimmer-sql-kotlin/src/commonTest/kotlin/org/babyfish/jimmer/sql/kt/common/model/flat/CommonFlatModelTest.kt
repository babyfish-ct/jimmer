package org.babyfish.jimmer.sql.kt.common.model.flat

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.kt.common.model.flat.dto.CompanyInput
import org.babyfish.jimmer.sql.kt.common.model.flat.dto.CompanyView
import org.babyfish.jimmer.sql.kt.common.model.flat.dto.DynamicCompanyInput
import org.babyfish.jimmer.sql.kt.common.model.flat.dto.MixedCompanyView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun country(id: Long = 1L, name: String = "CN"): Country = new(Country::class).by {
    this.id = id
    this.countryName = name
}

private fun province(
    id: Long = 2L,
    name: String = "GD",
    country: Country = country()
): Province = new(Province::class).by {
    this.id = id
    this.provinceName = name
    this.country = country
}

private fun city(
    id: Long = 3L,
    name: String = "SZ",
    province: Province = province()
): City = new(City::class).by {
    this.id = id
    this.cityName = name
    this.province = province
}

private fun street(
    id: Long = 4L,
    name: String = "Main",
    city: City = city()
): Street = new(Street::class).by {
    this.id = id
    this.streetName = name
    this.city = city
}

private fun company(
    id: Long = 5L,
    name: String = "Acme",
    value: Int = 42,
    street: Street = street()
): Company = new(Company::class).by {
    this.id = id
    this.companyName = name
    this.value = value
    this.street = street
}

class CommonFlatModelTest {

    @Test
    fun testFlatEntityMetadata() {
        val company = company()
        assertEquals("Acme", company.companyName)
        assertEquals(42, company.value)
        assertEquals("Main", company.street.streetName)
        assertEquals("SZ", company.street.city.cityName)
        assertEquals("GD", company.street.city.province.provinceName)
        assertEquals("CN", company.street.city.province.country.countryName)
        val companyType = (company as ImmutableSpi).__type()
        val streetType = (company.street as ImmutableSpi).__type()
        val cityType = (company.street.city as ImmutableSpi).__type()
        val provinceType = (company.street.city.province as ImmutableSpi).__type()
        val countryType = (company.street.city.province.country as ImmutableSpi).__type()
        assertEquals(setOf("id", "companyName", "street", "value"), companyType.props.keys)
        assertEquals(setOf("id", "streetName", "city"), streetType.props.keys)
        assertEquals(setOf("id", "cityName", "province"), cityType.props.keys)
        assertEquals(setOf("id", "provinceName", "country"), provinceType.props.keys)
        assertEquals(setOf("id", "countryName"), countryType.props.keys)
        assertEquals(ImmutablePropCategory.REFERENCE, companyType.getProp("street").category)
        assertEquals("street", CompanyProps.STREET.unwrap().name)
        assertEquals("streetName", StreetProps.STREET_NAME.unwrap().name)
        assertEquals("cityName", CityProps.CITY_NAME.unwrap().name)
        assertEquals("provinceName", ProvinceProps.PROVINCE_NAME.unwrap().name)
        assertEquals("countryName", CountryProps.COUNTRY_NAME.unwrap().name)
    }

    @Test
    fun testCompanyFlatViewDto() {
        val company = company()
        val view = CompanyView(company, tag = 7, tag2 = 3.5)
        assertEquals(5L, view.id)
        assertEquals("Acme", view.companyName)
        assertEquals(42, view.value)
        assertEquals("Main", view.streetName)
        assertEquals("SZ", view.cityName)
        assertEquals("GD", view.provinceName)
        assertEquals("CN", view.countryName)
        assertEquals(7, view.tag)
        assertEquals(3.5, view.tag2)
        val copy = view.copy(streetName = "Second", tag = 8)
        assertEquals("Second", copy.streetName)
        assertEquals(8, copy.tag)
        assertEquals("Main", view.streetName)
        assertEquals(
            view,
            CompanyView(5L, "Acme", 42, "Main", "SZ", "GD", "CN", 7, 3.5)
        )
        assertEquals(
            view.hashCode(),
            CompanyView(5L, "Acme", 42, "Main", "SZ", "GD", "CN", 7, 3.5).hashCode()
        )
        assertTrue(view.toString().contains("CompanyView("))
        val entity = view.toEntity()
        assertEquals(5L, entity.id)
        assertEquals("Acme", entity.companyName)
        assertEquals(42, entity.value)
        assertEquals("Main", entity.street.streetName)
        assertEquals("SZ", entity.street.city.cityName)
        assertEquals("GD", entity.street.city.province.provinceName)
        assertEquals("CN", entity.street.city.province.country.countryName)
        assertNotNull(CompanyView.METADATA)
    }

    @Test
    fun testMixedCompanyViewDto() {
        val view = MixedCompanyView(
            5L,
            "Acme",
            42,
            "Main",
            "SZ",
            MixedCompanyView.TargetOf_province(
                "GD",
                MixedCompanyView.TargetOf_province.TargetOf_country("CN")
            )
        )
        assertEquals("GD", view.province.provinceName)
        assertEquals("CN", view.province.country.countryName)
        val copy = view.copy(companyName = "Other")
        assertEquals("Other", copy.companyName)
        assertEquals("Acme", view.companyName)
        val entity = view.toEntity()
        assertEquals("Acme", entity.companyName)
        assertEquals("Main", entity.street.streetName)
        assertEquals("SZ", entity.street.city.cityName)
        assertEquals("GD", entity.street.city.province.provinceName)
        assertEquals("CN", entity.street.city.province.country.countryName)
        assertNotNull(MixedCompanyView.METADATA)
        val converted = MixedCompanyView(company())
        assertEquals("CN", converted.province.country.countryName)
    }

    @Test
    fun testCompanyInputDtos() {
        val input = CompanyInput(5L, "Acme", 42, 4L)
        assertEquals(4L, input.streetId)
        val entity = input.toEntity()
        assertEquals(5L, entity.id)
        assertEquals("Acme", entity.companyName)
        assertEquals(42, entity.value)
        assertEquals(4L, entity.street.id)
        val copy = input.copy(companyName = "Other")
        assertEquals("Other", copy.companyName)
        assertEquals("Acme", input.companyName)
        assertNotNull(CompanyInput.METADATA)

        val dynamic = DynamicCompanyInput(
            companyName = "Acme",
            value = 42,
            streetId = 4L
        )
        assertTrue(dynamic.isCompanyNameLoaded)
        assertTrue(dynamic.isValueLoaded)
        assertTrue(dynamic.isStreetIdLoaded)
        val empty = DynamicCompanyInput()
        assertFalse(empty.isCompanyNameLoaded)
        assertFalse(empty.isValueLoaded)
        assertFalse(empty.isStreetIdLoaded)
        val dynamicEntity = dynamic.toEntity()
        assertEquals("Acme", dynamicEntity.companyName)
        assertEquals(42, dynamicEntity.value)
        assertEquals(4L, dynamicEntity.street.id)
        assertNotNull(DynamicCompanyInput.METADATA)
    }
}
