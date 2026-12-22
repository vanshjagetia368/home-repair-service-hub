package edu.sst.homerepairservicehub.repository;

import edu.sst.homerepairservicehub.entity.Booking;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    Optional<Booking> findByRequest_Id(Long requestId);
    List<Booking> findByRequest_Owner_IdOrderByIdDesc(Long ownerId);
    List<Booking> findByProvider_EmailIgnoreCaseOrderByIdDesc(String email);
}
