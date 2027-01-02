package com.example.energier.server.model.request;


import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class HeartbeatRequest {
    /** Device code (the edgeId shared with its meters). */
    @Size(max = 64)
    private String code;
}
