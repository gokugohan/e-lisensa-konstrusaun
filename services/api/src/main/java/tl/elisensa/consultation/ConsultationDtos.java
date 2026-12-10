package tl.elisensa.consultation;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tl.elisensa.clock.ClockState;

public final class ConsultationDtos {

    private ConsultationDtos() {}

    public record SendConsultations(@NotEmpty List<ConsultationBody> bodies) {}

    public record GiveOpinion(@NotNull Opinion result, @Size(max = 2000) String note) {}

    /** What MOP staff see. */
    public record ConsultationView(UUID id, ConsultationBody body, LocalDate sentOn, LocalDate answeredOn,
                                   Opinion result, String note, ClockState clock,
                                   /** Q3: favourable by silence (art. 15). */ boolean tacit) {}

    /**
     * What an external body sees: the works and the plot, never the applicant's name or ID number
     * (data minimisation, project rule 6).
     */
    public record BodyConsultationView(UUID id, ConsultationBody body, String reference, String parcelCadastralId,
                                       String workType, String buildingUse, int floors, BigDecimal grossAreaM2,
                                       String description, LocalDate sentOn, LocalDate answeredOn, Opinion result,
                                       String note, ClockState clock) {}
}
