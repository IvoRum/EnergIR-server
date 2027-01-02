package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RegistrationRequest {
    @NotBlank @Email @Size(max = 254)
    @Size(max = 254)
    private String email;
    @NotBlank @Size(min = 12, max = 72)
    @Size(max = 72)
    private String password;
    @NotBlank @Size(max = 100)
    @Size(max = 255)
    private String firstName;
    @NotBlank @Size(max = 100)
    @Size(max = 255)
    private String lastName;
    @Size(max = 64)
    private String ipAddress;
    @Size(max = 64)
    private String macAddress;
}
