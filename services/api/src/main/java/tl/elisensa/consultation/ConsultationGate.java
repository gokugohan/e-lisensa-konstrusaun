package tl.elisensa.consultation;

import java.util.List;
import org.springframework.stereotype.Component;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.OpinionsGate;
import tl.elisensa.rules.RuleSet;

/**
 * Applies the legal setting on opinions (question 4, arts. 13(4), 15): none block the decision; all sent requests must
 * be answered first; or an unfavourable opinion of a binding body allows only a refusal.
 */
@Component
class ConsultationGate implements OpinionsGate {

    private final ConsultationRepository consultations;

    ConsultationGate(ConsultationRepository consultations) {
        this.consultations = consultations;
    }

    @Override
    public void requireDecidable(Application a, RuleSet rules, String outcome) {
        List<Consultation> all = consultations.findByApplicationIdOrderBySentOnAscBodyAsc(a.getId());
        // Q3 WAIT: MOP waits for every opinion asked for, whatever question 4 says.
        if (rules.opinionSilence() == RuleSet.OpinionSilence.WAIT && all.stream().anyMatch(c -> !c.isAnswered())) {
            throw new IllegalStateException("err.opinionsPending");
        }
        switch (rules.opinionsBeforeDecision()) {
            case NONE_BLOCK -> { }
            case ALL_REQUIRED -> {
                if (all.stream().anyMatch(c -> !c.isAnswered())) throw new IllegalStateException("err.opinionsPending");
            }
            case UNFAVOURABLE_BINDS -> {
                boolean bound = all.stream().anyMatch(c -> c.isAnswered() && c.getResult() == Opinion.UNFAVOURABLE
                        && rules.bindingBodies().contains(c.getBody().name()));
                if (bound && "APPROVE".equals(outcome)) throw new IllegalStateException("err.bindingUnfavourable");
            }
        }
    }
}
