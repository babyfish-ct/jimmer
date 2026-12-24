package org.babyfish.jimmer.sql.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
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

    @Serialized
    @NotEmpty(message = "title cannot be null")
    @TypeUseMarker("title")
    String title();

    @Serialized
    @NotEmpty(message = "Message list can not be empty")
    List<@NotBlank(message = "authorName cannot be null") String> authorNames();

    @Serialized
    List<@NotBlank(message = "tag cannot be null") String> tags();

    @Serialized
    Map<@NotBlank(message = "key cannot be null") String, @Positive(message = "val must be positive") Integer> metrics();

    @Serialized
    List<List<@NotBlank(message = "cell cannot be null") String>> matrix();

    @Serialized
    List<@javax.validation.constraints.NotBlank(message = "javaxItem cannot be null") String> javaxItems();

    @Serialized
    @TypeUseMarker("pages")
    int pages();
}
