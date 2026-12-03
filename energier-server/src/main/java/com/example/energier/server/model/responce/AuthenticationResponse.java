package com.example.energier.server.model.responce;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AuthenticationResponse {
    @JsonProperty("access_token")
    private String accessToken;
    private String role;

    /** Filled only for exactly one membership; null for zero or multiple companies. */
    private Integer companyId;
    private String companyCode;
    private String companyName;
}
