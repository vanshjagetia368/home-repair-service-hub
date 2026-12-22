package edu.sst.homerepairservicehub.repository;

import edu.sst.homerepairservicehub.entity.RepairRequest;
import edu.sst.homerepairservicehub.entity.RequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RepairRequestRepository extends JpaRepository<RepairRequest, Long> {
    @Query("select distinct r from RepairRequest r join r.tags t where lower(t) = lower(:tag)")
    List<RepairRequest> findDistinctByTag(@Param("tag") String tag);

    List<RepairRequest> findByOwner_Id(Long ownerId);
    List<RepairRequest> findByStatus(RequestStatus status);

    @Query("select distinct r from RepairRequest r join r.tags t where r.status = :status and lower(t) = lower(:category)")
    List<RepairRequest> findOpenByCategory(@Param("status") RequestStatus status, @Param("category") String category);

    List<RepairRequest> findByStatusAndAreaIgnoreCase(RequestStatus status, String area);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RepairRequest r where r.id = :id")
    Optional<RepairRequest> findByIdForUpdate(@Param("id") Long id);
}
