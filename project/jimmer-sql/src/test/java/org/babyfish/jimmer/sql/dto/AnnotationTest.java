package org.babyfish.jimmer.sql.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.babyfish.jimmer.sql.model.dto.ArrayArgumentsArrayView;
import org.babyfish.jimmer.sql.model.dto.ArrayArgumentsDefaultView;
import org.babyfish.jimmer.sql.model.dto.ArrayArgumentsEmptyView;
import org.babyfish.jimmer.sql.model.dto.ArrayArgumentsPositionalView;
import org.babyfish.jimmer.sql.model.dto.ArrayArgumentsSingletonView;
import org.babyfish.jimmer.sql.model.dto.DynamicTypeUseBookInput;
import org.babyfish.jimmer.sql.model.dto.FuzzyTypeUseBookInput;
import org.babyfish.jimmer.sql.model.dto.TypeUseBookInput;
import org.babyfish.jimmer.sql.model.dto.TypeUseBookView;
import org.babyfish.jimmer.sql.model.dto.UserView;
import org.babyfish.jimmer.sql.model.filter.User;
import org.hibernate.validator.HibernateValidator;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import testpkg.annotations.ArrayArguments;
import testpkg.annotations.Serializable;
import testpkg.annotations.TypeUseMarker;

import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

public class AnnotationTest {

    @Test
    public void testArrayArguments() {
        ArrayArguments singleton = ArrayArgumentsSingletonView.class.getAnnotation(ArrayArguments.class);
        Assertions.assertArrayEquals(new int[]{10}, singleton.value());
        Assertions.assertArrayEquals(new Class<?>[]{int.class}, singleton.numberClass());
        Assertions.assertArrayEquals(new int[]{20}, singleton.n()[0].value());
        Assertions.assertEquals(7, singleton.m().value());

        ArrayArguments positional = ArrayArgumentsPositionalView.class.getAnnotation(ArrayArguments.class);
        Assertions.assertArrayEquals(new int[]{10, 20}, positional.value());
        Assertions.assertArrayEquals(new int[]{30, 40}, positional.n()[0].value());

        ArrayArguments array = ArrayArgumentsArrayView.class.getAnnotation(ArrayArguments.class);
        Assertions.assertArrayEquals(new int[]{1, 2}, array.value());
        Assertions.assertArrayEquals(new Class<?>[]{int.class, long.class}, array.numberClass());
        Assertions.assertEquals(2, array.n().length);
        Assertions.assertArrayEquals(new int[]{3, 4}, array.n()[0].value());
        Assertions.assertArrayEquals(new int[]{5, 6}, array.n()[1].value());

        ArrayArguments empty = ArrayArgumentsEmptyView.class.getAnnotation(ArrayArguments.class);
        Assertions.assertArrayEquals(new int[0], empty.value());
        Assertions.assertEquals(0, empty.numberClass().length);
        Assertions.assertEquals(0, empty.n().length);

        ArrayArguments defaults = ArrayArgumentsDefaultView.class.getAnnotation(ArrayArguments.class);
        Assertions.assertArrayEquals(new int[]{7}, defaults.value());
        Assertions.assertArrayEquals(new int[]{9}, defaults.n()[0].value());
    }

    @Test
    public void testEntityAnnotations() throws NoSuchMethodException {
        Serializable a1 = UserView.class.getAnnotation(Serializable.class);
        Serializable a2 = UserView.class.getMethod("getName").getAnnotation(Serializable.class);
        Assertions.assertEquals(User.class, a1.with());
        Assertions.assertEquals(String.class, a2.with());
    }

    @Test
    public void testTypeArgumentAnnotations() throws NoSuchMethodException, NoSuchFieldException {
        AnnotatedParameterizedType getterAuthors =
                (AnnotatedParameterizedType) TypeUseBookInput.class.getMethod("getAuthorNames").getAnnotatedReturnType();
        NotBlank getterAuthorElem = getterAuthors.getAnnotatedActualTypeArguments()[0].getAnnotation(NotBlank.class);
        Assertions.assertNotNull(getterAuthorElem);
        Assertions.assertEquals("authorName cannot be null", getterAuthorElem.message());

        AnnotatedParameterizedType fieldAuthors =
                (AnnotatedParameterizedType) TypeUseBookInput.class.getDeclaredField("authorNames").getAnnotatedType();
        NotBlank fieldAuthorElem = fieldAuthors.getAnnotatedActualTypeArguments()[0].getAnnotation(NotBlank.class);
        Assertions.assertNotNull(fieldAuthorElem);
        Assertions.assertEquals("authorName cannot be null", fieldAuthorElem.message());

        AnnotatedParameterizedType tagsType =
                (AnnotatedParameterizedType) TypeUseBookView.class.getMethod("getTags").getAnnotatedReturnType();
        Assertions.assertEquals("tag cannot be null", tagsType.getAnnotatedActualTypeArguments()[0].getAnnotation(NotBlank.class).message());

        AnnotatedParameterizedType metricsType =
                (AnnotatedParameterizedType) TypeUseBookInput.class.getMethod("getMetrics").getAnnotatedReturnType();
        Assertions.assertEquals("key cannot be null", metricsType.getAnnotatedActualTypeArguments()[0].getAnnotation(NotBlank.class).message());
        Assertions.assertEquals("val must be positive", metricsType.getAnnotatedActualTypeArguments()[1].getAnnotation(Positive.class).message());

        AnnotatedParameterizedType outerMatrix =
                (AnnotatedParameterizedType) TypeUseBookInput.class.getMethod("getMatrix").getAnnotatedReturnType();
        AnnotatedParameterizedType innerMatrix =
                (AnnotatedParameterizedType) outerMatrix.getAnnotatedActualTypeArguments()[0];
        Assertions.assertEquals("cell cannot be null", innerMatrix.getAnnotatedActualTypeArguments()[0].getAnnotation(NotBlank.class).message());

        AnnotatedParameterizedType javaxType =
                (AnnotatedParameterizedType) TypeUseBookInput.class.getMethod("getJavaxItems").getAnnotatedReturnType();
        Assertions.assertEquals(
                "javaxItem cannot be null",
                javaxType.getAnnotatedActualTypeArguments()[0]
                        .getAnnotation(javax.validation.constraints.NotBlank.class)
                        .message()
        );

        AnnotatedType titleReturn = TypeUseBookInput.class.getMethod("getTitle").getAnnotatedReturnType();
        Assertions.assertEquals("title", titleReturn.getAnnotation(TypeUseMarker.class).value());
        Assertions.assertEquals(
                "pages",
                TypeUseBookInput.class.getMethod("getPages").getAnnotatedReturnType().getAnnotation(TypeUseMarker.class).value()
        );
        Assertions.assertEquals(
                "pages",
                DynamicTypeUseBookInput.class.getMethod("getPages").getAnnotatedReturnType().getAnnotation(TypeUseMarker.class).value()
        );

        AnnotatedParameterizedType fuzzyAuthors =
                (AnnotatedParameterizedType) FuzzyTypeUseBookInput.class.getMethod("getAuthorNames").getAnnotatedReturnType();
        Assertions.assertEquals("authorName cannot be null", fuzzyAuthors.getAnnotatedActualTypeArguments()[0].getAnnotation(NotBlank.class).message());

        try (ValidatorFactory factory = Validation
                .byProvider(HibernateValidator.class)
                .configure()
                .messageInterpolator(new ParameterMessageInterpolator())
                .buildValidatorFactory()) {
            Validator validator = factory.getValidator();
            TypeUseBookInput invalid = new TypeUseBookInput();
            invalid.setTitle("Valid");
            invalid.setAuthorNames(Arrays.asList("  "));
            invalid.setTags(Arrays.asList(""));
            invalid.setMetrics(Collections.singletonMap("", -1));
            invalid.setMatrix(Collections.singletonList(Collections.singletonList("ok")));
            invalid.setJavaxItems(Collections.singletonList("ok"));
            invalid.setPages(1);

            Set<String> messages = validator.validate(invalid).stream()
                    .map(ConstraintViolation::getMessage)
                    .collect(Collectors.toSet());
            Assertions.assertTrue(messages.contains("authorName cannot be null"), "Actual: " + messages);
            Assertions.assertTrue(messages.contains("tag cannot be null"), "Actual: " + messages);
            Assertions.assertTrue(messages.contains("key cannot be null"), "Actual: " + messages);
            Assertions.assertTrue(messages.contains("val must be positive"), "Actual: " + messages);

            TypeUseBookInput valid = new TypeUseBookInput();
            valid.setTitle("Valid");
            valid.setAuthorNames(Collections.singletonList("Alice"));
            valid.setTags(Collections.singletonList("java"));
            valid.setMetrics(Collections.singletonMap("pages", 100));
            valid.setMatrix(Collections.singletonList(Collections.singletonList("cell")));
            valid.setJavaxItems(Collections.singletonList("ok"));
            valid.setPages(1);
            Assertions.assertTrue(validator.validate(valid).isEmpty());
        }
    }
}
