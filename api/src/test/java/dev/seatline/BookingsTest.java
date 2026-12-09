package dev.seatline;

import dev.seatline.dto.CreateHoldRequest;
 
import dev.seatline.service.Bookings;
import dev.seatline.model.postgresql.BookingRepository;
import dev.seatline.model.postgresql.OutboxRepository;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.*;

@org.springframework.security.test.context.support.WithMockUser(username="alice")
@DataJpaTest
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@Import({dev.seatline.config.BookingMethodSecurity.class, Bookings.class, BookingRepository.class, OutboxRepository.class})
@Testcontainers
class BookingsTest {
    @Container static final PostgreSQLContainer<?> postgres=new PostgreSQLContainer<>("postgres:16-alpine");
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",postgres::getJdbcUrl);
        registry.add("spring.datasource.username",postgres::getUsername);
        registry.add("spring.datasource.password",postgres::getPassword);
    }
    @Autowired Bookings bookings;

    @Test void serviceRejectsAnotherOwnerBeforeLookup() {
        assertThatThrownBy(() -> bookings.receipt("bob", UUID.randomUUID()))
            .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }

    @Test void reorderedRetryKeepsTheOriginalHoldAndDeadline() {
        UUID key=UUID.randomUUID();
        var initial=bookings.reserve("alice",key,new CreateHoldRequest(1,List.of("A1","A2")));
        assertThat(bookings.reserve("alice",key,new CreateHoldRequest(1,List.of("A2","A1"))))
            .isEqualTo(initial);
    }

    @Test void changingSeatsWithTheSameKeyConflicts() {
        UUID key=UUID.randomUUID();
        bookings.reserve("alice",key,new CreateHoldRequest(1,List.of("A1")));
        assertThatThrownBy(() -> bookings.reserve("alice",key,new CreateHoldRequest(1,List.of("A2"))))
            .isInstanceOf(ResponseStatusException.class).hasMessageContaining("IDEMPOTENCY_KEY_REUSED");
    }
}
