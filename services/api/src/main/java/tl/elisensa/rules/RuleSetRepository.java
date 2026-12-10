package tl.elisensa.rules;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuleSetRepository extends JpaRepository<RuleSetVersion, Integer> {

    Optional<RuleSetVersion> findFirstByOrderByVersionDesc();

    List<RuleSetVersion> findAllByOrderByVersionDesc();
}
