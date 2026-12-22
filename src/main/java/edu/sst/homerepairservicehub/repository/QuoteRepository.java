package edu.sst.homerepairservicehub.repository;

import edu.sst.homerepairservicehub.entity.Quote;
import edu.sst.homerepairservicehub.entity.QuoteStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface QuoteRepository extends JpaRepository<Quote, Long> {
    @Query("select q.request.id from Quote q where q.id = :quoteId")
    Optional<Long> findRequestIdByQuoteId(@Param("quoteId") Long quoteId);

    List<Quote> findByRequest_IdOrderByIdAsc(Long requestId);
    List<Quote> findByRequest_IdAndStatus(Long requestId, QuoteStatus status);
    Optional<Quote> findByIdAndProvider_EmailIgnoreCase(Long id, String email);
    boolean existsByRequest_IdAndProvider_IdAndStatus(Long requestId, Long providerId, QuoteStatus status);
}
