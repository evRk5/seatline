package dev.seatline.common.mapper;

import dev.seatline.dto.*;
import dev.seatline.model.*;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BookingMapper {
    HoldResponse toResponse(Hold hold);
    ShowResponse toResponse(Show show);
    SeatResponse toResponse(SeatAvailability seat);
    TicketResponse toResponse(Ticket ticket);
    List<ShowResponse> shows(List<Show> shows);
    List<SeatResponse> seats(List<SeatAvailability> seats);
    List<TicketResponse> tickets(List<Ticket> tickets);
}
