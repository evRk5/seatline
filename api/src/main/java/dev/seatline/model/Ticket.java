package dev.seatline.model;

import java.util.UUID;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "tickets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ticket {
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;
    @Column(name = "booking", nullable = false)
    private UUID bookingId;
    @Column(name = "seat", nullable = false)
    private String seat;
}
