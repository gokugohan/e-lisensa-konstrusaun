package tl.elisensa.applications;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ApplicationRepository extends JpaRepository<Application, UUID> {

    java.util.Optional<Application> findByLicenceNumber(String licenceNumber);

    java.util.Optional<Application> findByReference(String reference);

    List<Application> findByOwnerSubjectOrderByCreatedOnDescReferenceDesc(String ownerSubject);

    List<Application> findByStatusIn(Collection<ApplicationStatus> statuses);

    List<Application> findByApplicantIdNumberOrderByCreatedOnDesc(String applicantIdNumber);

    @Query(value = "select nextval('application_reference_seq')", nativeQuery = true)
    long nextReferenceNumber();

    @Query(value = "select nextval('licence_number_seq')", nativeQuery = true)
    long nextLicenceNumber();

    java.util.Optional<Application> findByUseLicenceNumber(String useLicenceNumber);

    @Query(value = "select nextval('use_licence_number_seq')", nativeQuery = true)
    long nextUseLicenceNumber();
}
