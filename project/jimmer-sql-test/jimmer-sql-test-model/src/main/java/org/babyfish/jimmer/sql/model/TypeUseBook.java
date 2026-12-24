package org.babyfish.jimmer.sql.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import org.babyfish.jimmer.Scalar;
import org.babyfish.jimmer.sql.Entity;
import org.babyfish.jimmer.sql.Id;
import org.babyfish.jimmer.sql.Serialized;
import testpkg.annotations.TypeUseMarker;

import java.util.List;
import java.util.Map;

@Entity
public interface TypeUseBook {

    @Id
    long id();

    @NotEmpty(message = "title不能为空")
    @TypeUseMarker("title")
    String title();

    @NotEmpty(message = "列表不能为空")
    List<@NotBlank(message = "authorName不能为空") String> authorNames();

    @Scalar
    List<@NotBlank(message = "tag不能为空") String> tags();

    @Serialized
    Map<@NotBlank(message = "key不能为空") String, @Positive(message = "val必须为正") Integer> metrics();

    @Serialized
    List<List<@NotBlank(message = "cell不能为空") String>> matrix();

    List<@javax.validation.constraints.NotBlank(message = "javaxItem不能为空") String> javaxItems();

    @TypeUseMarker("pages")
    int pages();
}
