package com.example.energier.server.model.request;



import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.example.energier.server.config.PublicIdDeserializers;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Partial update. {@code parentId} semantics: omitted/null keeps the current
 * parent, {@code 0} moves the group to the root, {@code >0} re-parents it.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateGroupNodeRequest {
    @Size(max = 200)
    private String name;
    @Size(max = 2000)
    private String description;
    @Size(max = 32)
    private String color;
    /** GAS only; omitted/null keeps the current value. Set 1 to remove correction. */
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double gasCoefficient;
    @Positive
    @JsonDeserialize(using = PublicIdDeserializers.IntId.class)
    private Integer parentId;
}
