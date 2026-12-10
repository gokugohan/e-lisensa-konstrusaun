package tl.elisensa.documents;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.flowable.dmn.api.DmnDecisionService;
import org.springframework.stereotype.Service;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.SubmissionDocuments;
import tl.elisensa.shared.MissingDocumentsException;

/**
 * Required documents from the DMN table dmn/document-checklist.dmn (DL 9/2022 arts. 10(2), 11, 12, 17; R8).
 * The rules live in the table, not here.
 */
@Service
public class ChecklistService implements SubmissionDocuments {

    public record Item(String kind, int stage, boolean uploaded) {}

    private final DmnDecisionService decisions;
    private final DocumentRepository documents;

    public ChecklistService(DmnDecisionService decisions, DocumentRepository documents) {
        this.decisions = decisions;
        this.documents = documents;
    }

    /** The required documents of an application under a regime, each marked uploaded or not. */
    public List<Item> checklist(Application a, String regime) {
        Set<String> have = documents.findByApplicationIdAndRemovedOnIsNullOrderByStageAscKindAscUploadedOnAsc(a.getId()).stream()
                .map(Document::getKind).collect(Collectors.toSet());
        return required(a, regime).stream()
                .map(r -> new Item(r.kind(), r.stage(), have.contains(r.kind())))
                .toList();
    }

    @Override
    public void requireComplete(Application a, String regime, int stage) {
        List<String> missing = checklist(a, regime).stream()
                .filter(i -> i.stage() == stage && !i.uploaded())
                .map(Item::kind)
                .toList();
        if (!missing.isEmpty()) throw new MissingDocumentsException(missing);
    }

    private record Required(String kind, int stage) {}

    private List<Required> required(Application a, String regime) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("regime", regime);
        vars.put("workType", a.getWorkType());
        vars.put("envRisk", a.isEnvRisk());
        vars.put("ownerIsApplicant", a.isOwnerIsApplicant());
        vars.put("landTitled", a.isLandTitled());
        vars.put("costUsd", a.getCostUsd().doubleValue());
        List<Map<String, Object>> rows = decisions.createExecuteDecisionBuilder()
                .decisionKey("documentChecklist")
                .variables(vars)
                .execute();
        return rows.stream()
                .map(r -> new Required((String) r.get("kind"), ((Number) r.get("stage")).intValue()))
                .toList();
    }
}
