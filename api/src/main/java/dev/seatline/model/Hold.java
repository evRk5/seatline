package dev.seatline.model;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "holds")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Hold {
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;
    @Column(name = "owner_id", nullable = false)
    private String ownerId;
    @Column(name = "request_key", nullable = false)
    private UUID requestKey;
    @Column(name = "show_id", nullable = false)
    private long showId;
    @Column(name = "seats", nullable = false, columnDefinition = "text[]")
    private String[] seats;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(name = "confirmed", nullable = false)
    private boolean confirmed;
}
