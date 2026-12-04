package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * A banner image shown in the web client.
 *
 * <p>One row per target: a banner with a {@link #product} is the product's
 * banner, a banner without one is the company's home-page banner. The image
 * bytes live in the database so the deployment needs no shared file storage.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "banner",
        uniqueConstraints = @UniqueConstraint(name = "uk_banner_product", columnNames = "product_id")
)
public class Banner {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_banner_seq")
    @SequenceGenerator(name = "energir_banner_seq", sequenceName = "energir_banner_seq", allocationSize = 1)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    /** Null means the company's home-page banner. */
    @ManyToOne
    @JoinColumn(name = "product_id")
    private Product product;

    /**
     * Read-only mirror of the {@code product_id} column. Lets queries filter
     * and project the target without joining the product table.
     */
    @Column(name = "product_id", insertable = false, updatable = false)
    private Integer productId;

    /** MIME type of {@link #data}, e.g. {@code image/png}. */
    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    /** Original file name, kept for the download header. */
    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "size", nullable = false)
    private long size;

    /**
     * Focal point used for {@code object-position} when the banner is cropped
     * into its container. Both axes are percentages (0–100); 50/50 is centered.
     */
    @Builder.Default
    @Column(name = "position_x")
    private Double positionX = 50.0;

    @Builder.Default
    @Column(name = "position_y")
    private Double positionY = 50.0;

    /** HORIZONTAL or VERTICAL; controls the product detail layout. */
    @Builder.Default
    @Column(name = "orientation", length = 16)
    private String orientation = "HORIZONTAL";

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @Column(name = "data", nullable = false, columnDefinition = "bytea")
    private byte[] data;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;

    @Column(name = "updated_on", nullable = false)
    private Instant updatedOn;
}
