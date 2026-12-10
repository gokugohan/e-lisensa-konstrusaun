package tl.elisensa.eligibility;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.flowable.dmn.api.DmnDecisionService;
import org.springframework.stereotype.Service;

/** Runs the eligibility DMN table (dmn/eligibility.dmn). The rules live in the table, not here. */
@Service
public class EligibilityService {

    private final DmnDecisionService decisions;

    public EligibilityService(DmnDecisionService decisions) {
        this.decisions = decisions;
    }

    public EligibilityResult check(EligibilityRequest r) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("workType", r.workType());
        vars.put("riskZone", r.riskZone());
        vars.put("publicEntity", r.publicEntity());
        vars.put("urban", r.urban());
        vars.put("traditionalSingleFamily", r.traditionalSingleFamily());
        vars.put("costUsd", r.costUsd());
        vars.put("externalInfra", r.externalInfra());
        vars.put("floors", r.floors());
        vars.put("envRisk", r.envRisk());
        vars.put("areaM2", r.areaM2());

        Map<String, Object> out = decisions.createExecuteDecisionBuilder()
                .decisionKey("eligibility")
                .variables(vars)
                .executeWithSingleResult();

        List<EligibilityResult.Check> checks = List.of(
                new EligibilityResult.Check("chk.cost", r.costUsd() < 25000),
                new EligibilityResult.Check("chk.infra", !r.externalInfra()),
                new EligibilityResult.Check("chk.floors", r.floors() <= 1),
                new EligibilityResult.Check("chk.env", !r.envRisk() && !r.riskZone()),
                new EligibilityResult.Check("chk.area", r.areaM2() <= 100));

        return new EligibilityResult((String) out.get("outcome"), (String) out.get("reasonKey"), checks);
    }
}
