package com.example.energier.server.model.request;


import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateDeviceRequest {
    @Size(max = 64)
    private String code;
    @Size(max = 200)
    private String name;
    @Size(max = 2000)
    private String description;
    @Size(max = 200)
    private String location;
    @Size(max = 64)
    private String type;
    @Size(max = 64)
    private String communicationType;
    @Size(max = 32)
    private String port;
    @Size(max = 32)
    private String baudrate;
    @Size(max = 32)
    private String parity;
    @Size(max = 16)
    private String dataBits;
    @Size(max = 32)
    private String status;
    private Instant lastSeen;
}
