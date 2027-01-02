package com.example.energier.server.model.request;


import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Renames / restyles a product group. Send the fields you want to change. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateProductGroupRequest {
    @Size(max = 200)
    private String name;
    @Size(max = 2000)
    private String description;
    @Size(max = 32)
    private String color;
}
