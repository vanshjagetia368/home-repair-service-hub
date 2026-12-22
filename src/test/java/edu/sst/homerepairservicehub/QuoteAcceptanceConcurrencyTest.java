package edu.sst.homerepairservicehub;

import edu.sst.homerepairservicehub.dto.QuoteCreateRequest;
import edu.sst.homerepairservicehub.dto.CustomerProfileCreateRequest;
import edu.sst.homerepairservicehub.dto.CustomerProfilePatchRequest;
import edu.sst.homerepairservicehub.dto.RepairRequestCreateRequest;
import edu.sst.homerepairservicehub.dto.RepairRequestPatchRequest;
import edu.sst.homerepairservicehub.dto.RepairRequestReplaceRequest;
import edu.sst.homerepairservicehub.entity.*;
import edu.sst.homerepairservicehub.exception.ApiException;
import edu.sst.homerepairservicehub.repository.*;
import edu.sst.homerepairservicehub.service.QuoteService;
import edu.sst.homerepairservicehub.service.RepairRequestService;
import edu.sst.homerepairservicehub.service.CustomerProfileService;
import edu.sst.homerepairservicehub.service.BookingService;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class QuoteAcceptanceConcurrencyTest {
    @Autowired AccountRepository accountRepository;
    @Autowired CustomerProfileRepository profileRepository;
    @Autowired RepairRequestRepository requestRepository;
    @Autowired QuoteRepository quoteRepository;
    @Autowired BookingRepository bookingRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired RepairRequestService repairRequestService;
    @Autowired QuoteService quoteService;
    @Autowired CustomerProfileService customerProfileService;
    @Autowired BookingService bookingService;
    @Autowired MockMvc mockMvc;

    @BeforeEach
    void clearDatabase() {
        bookingRepository.deleteAll();
        notificationRepository.deleteAll();
        quoteRepository.deleteAll();
        requestRepository.deleteAll();
        profileRepository.deleteAll();
        accountRepository.deleteAll();
    }

    @Test
    void profileCreateSearchAndPatchPreserveUnchangedFields() throws Exception {
        Account customer = account("sam@example.test", Role.CUSTOMER);
        Long profileId = as(customer, () -> customerProfileService.create(new CustomerProfileCreateRequest(
                "Sam Patel", "sam@example.test", "Customer in North District", List.of("north-district")
        )).id());

        var searchResults = as(customer, () -> customerProfileService.searchByTag("NORTH-DISTRICT"));
        assertEquals(1, searchResults.size());
        var patched = as(customer, () -> customerProfileService.patch(profileId,
                new CustomerProfilePatchRequest("Sam P.", null, null, null)));
        assertEquals("Sam P.", patched.name());
        assertEquals("Customer in North District", patched.description());
        assertEquals(List.of("north-district"), patched.tags());

        assertThrows(edu.sst.homerepairservicehub.exception.ApiException.class,
                () -> as(customer, () -> customerProfileService.create(new CustomerProfileCreateRequest(
                        "Duplicate", "sam@example.test", "Duplicate profile", List.of()
                ))));
    }

    @Test
    void profileAndRequestCrudSearchAndReplacementWork() throws Exception {
        Account customer = account("crud@example.test", Role.CUSTOMER);
        Long profileId = as(customer, () -> customerProfileService.create(new CustomerProfileCreateRequest(
                "Sam Patel", "crud@example.test", "Customer in North District", List.of("north-district")
        )).id());
        var replacedProfile = as(customer, () -> customerProfileService.replace(profileId,
                new edu.sst.homerepairservicehub.dto.CustomerProfileReplaceRequest(
                        "Sam Patel", "crud@example.test", "Customer north side", List.of("north-district"))));
        assertEquals("Customer north side", replacedProfile.description());
        assertEquals(1, as(customer, customerProfileService::findAll).size());
        assertEquals(profileId, as(customer, () -> customerProfileService.findById(profileId)).id());

        Long requestId = as(customer, () -> repairRequestService.create(new RepairRequestCreateRequest(
                "Kitchen tap", "Tap leaks at the base", profileId, List.of("plumbing"),
                "North District", LocalDate.now().plusDays(5), "42 North District Road", null
        )).id());
        var replacedRequest = as(customer, () -> repairRequestService.replace(requestId,
                new RepairRequestReplaceRequest("Kitchen faucet", "Tap leaks under the sink", profileId,
                        List.of("plumbing", "kitchen"), "North District", LocalDate.now().plusDays(6),
                        "42 North District Road")));
        assertEquals("Kitchen faucet", replacedRequest.title());
        var patchedRequest = as(customer, () -> repairRequestService.patch(requestId,
                new RepairRequestPatchRequest("Kitchen tap", null, null, null, null, null)));
        assertEquals("Tap leaks under the sink", patchedRequest.description());
        assertEquals(1, as(customer, repairRequestService::findAll).size());
        assertEquals(requestId, as(customer, () -> repairRequestService.findById(requestId)).id());
        assertEquals(1, as(customer, () -> repairRequestService.searchByTag("PLUMBING")).size());
        assertEquals(1, as(customer, () -> repairRequestService.findByOwnerId(profileId)).size());
        ApiException missingOwner = assertThrows(ApiException.class,
                () -> as(customer, () -> repairRequestService.findByOwnerId(Long.MAX_VALUE)));
        assertEquals(404, missingOwner.getStatus().value());
    }

    @Test
    void invalidTagElementsReturn400AndMissingOrDuplicateProfilesReturnExpectedStatuses() throws Exception {
        Account customer = account("api-customer@example.test", Role.CUSTOMER);
        Long profileId = as(customer, () -> customerProfileService.create(new CustomerProfileCreateRequest(
                "API Customer", "api-customer@example.test", "North District", List.of("north-district")
        )).id());

        mockMvc.perform(patch("/api/profiles/{id}", profileId)
                        .with(jwt().jwt(token -> token.subject(customer.getEmail()).claim("role", "CUSTOMER")))
                        .contentType(APPLICATION_JSON)
                        .content("{\"tags\":[null]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/profiles/{id}", Long.MAX_VALUE)
                        .with(jwt().jwt(token -> token.subject(customer.getEmail()).claim("role", "CUSTOMER"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(get("/api/listings/{id}", Long.MAX_VALUE)
                        .with(jwt().jwt(token -> token.subject(customer.getEmail()).claim("role", "CUSTOMER"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        Account secondCustomer = account("other-customer@example.test", Role.CUSTOMER);
        mockMvc.perform(post("/api/profiles")
                        .with(jwt().jwt(token -> token.subject(secondCustomer.getEmail()).claim("role", "CUSTOMER")))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"Duplicate","email":"API-CUSTOMER@example.test","description":"Duplicate email","tags":["north-district"]}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(patch("/api/listings/{id}", 1)
                        .with(jwt().jwt(token -> token.subject(customer.getEmail()).claim("role", "CUSTOMER")))
                        .contentType(APPLICATION_JSON)
                        .content("{\"tags\":[null]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerCanUploadAnImageToTheirOpenRequest() throws Exception {
        Account customer = account("photo-customer@example.test", Role.CUSTOMER);
        Long profileId = as(customer, () -> customerProfileService.create(new CustomerProfileCreateRequest(
                "Photo Customer", "photo-customer@example.test", "North District", List.of("north-district")
        )).id());
        Long requestId = as(customer, () -> repairRequestService.create(new RepairRequestCreateRequest(
                "Leaking tap", "Tap leaks", profileId, List.of("plumbing"),
                "North District", LocalDate.now().plusDays(5), "42 North District Road", null
        )).id());
        MockMultipartFile image = new MockMultipartFile("file", "tap.png", "image/png", new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/api/listings/{id}/photo", requestId)
                        .file(image)
                        .with(jwt().jwt(token -> token.subject(customer.getEmail()).claim("role", "CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoUrl").isNotEmpty());
    }

    @Test
    void onlyOneConcurrentQuoteAcceptanceCreatesABooking() throws Exception {
        Account customer = account("customer@example.test", Role.CUSTOMER);
        Account providerOne = account("provider1@example.test", Role.PROVIDER);
        Account providerTwo = account("provider2@example.test", Role.PROVIDER);
        CustomerProfile profile = new CustomerProfile();
        profile.setName("Sam Patel");
        profile.setEmail("sam@example.test");
        profile.setDescription("Customer in North District");
        profile.setTags(List.of("north-district"));
        profile.setAccount(customer);
        profile = profileRepository.save(profile);

        Long ownerId = profile.getId();
        Long requestId = as(customer, () -> repairRequestService.create(new RepairRequestCreateRequest(
                "Leaking kitchen tap", "Kitchen tap leaks at the base", ownerId,
                List.of("plumbing"), "North District", LocalDate.now().plusDays(5),
                "42 North District Road", null
        )).id());
        Long quoteOne = as(providerOne, () -> quoteService.create(requestId,
                new QuoteCreateRequest(new BigDecimal("125.00"), LocalDate.now().plusDays(5), "Repair and parts")).id());
        Long quoteTwo = as(providerTwo, () -> quoteService.create(requestId,
                new QuoteCreateRequest(new BigDecimal("140.00"), LocalDate.now().plusDays(6), "Replacement tap")).id());
        assertNull(as(providerOne, () -> repairRequestService.findById(requestId)).exactAddress());

        CountDownLatch start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> attemptAccept(customer, quoteOne, start));
            var second = executor.submit(() -> attemptAccept(customer, quoteTwo, start));
            start.countDown();
            int successes = first.get() + second.get();
            assertEquals(1, successes);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, bookingRepository.count());
        assertEquals(RequestStatus.BOOKED, requestRepository.findById(requestId).orElseThrow().getStatus());
        assertEquals(1, quoteRepository.findByRequest_IdAndStatus(requestId, QuoteStatus.ACCEPTED).size());
        assertEquals(1, quoteRepository.findByRequest_IdAndStatus(requestId, QuoteStatus.CLOSED).size());
        Booking booking = bookingRepository.findAll().get(0);
        Account winningProvider = accountRepository.findById(booking.getProvider().getId()).orElseThrow();
        Account losingProvider = winningProvider.getId().equals(providerOne.getId()) ? providerTwo : providerOne;
        assertEquals("42 North District Road",
                as(winningProvider, () -> bookingService.findById(booking.getId())).exactAddress());
        assertThrows(ApiException.class, () -> as(losingProvider, () -> bookingService.findById(booking.getId())));
        assertThrows(ApiException.class, () -> as(losingProvider,
                () -> bookingService.updateStatus(booking.getId(), BookingStatus.IN_PROGRESS)));
        assertEquals(BookingStatus.IN_PROGRESS,
                as(winningProvider, () -> bookingService.updateStatus(booking.getId(), BookingStatus.IN_PROGRESS)).status());
        assertEquals(BookingStatus.COMPLETED,
                as(winningProvider, () -> bookingService.updateStatus(booking.getId(), BookingStatus.COMPLETED)).status());
        assertEquals(3, notificationRepository.count());
    }

    @Test
    void acceptingAndWithdrawingOneQuoteCannotBothSucceed() throws Exception {
        Scenario scenario = createScenario("withdraw");
        CountDownLatch start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var acceptance = executor.submit(() -> attemptAccept(scenario.customer(), scenario.quoteId(), start));
            var withdrawal = executor.submit(() -> attemptWithdraw(scenario.provider(), scenario.quoteId(), start));
            start.countDown();
            assertEquals(1, acceptance.get() + withdrawal.get());
        } finally {
            executor.shutdownNow();
        }

        Quote quote = quoteRepository.findById(scenario.quoteId()).orElseThrow();
        RepairRequest request = requestRepository.findById(scenario.requestId()).orElseThrow();
        if (quote.getStatus() == QuoteStatus.ACCEPTED) {
            assertEquals(RequestStatus.BOOKED, request.getStatus());
            assertEquals(1, bookingRepository.count());
        } else {
            assertEquals(QuoteStatus.WITHDRAWN, quote.getStatus());
            assertEquals(RequestStatus.OPEN, request.getStatus());
            assertEquals(0, bookingRepository.count());
        }
    }

    @Test
    void acceptingAndCancellingOneRequestCannotCreateABookingForACancelledRequest() throws Exception {
        Scenario scenario = createScenario("cancel");
        CountDownLatch start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var acceptance = executor.submit(() -> attemptAccept(scenario.customer(), scenario.quoteId(), start));
            var cancellation = executor.submit(() -> attemptCancel(scenario.customer(), scenario.requestId(), start));
            start.countDown();
            assertEquals(1, acceptance.get() + cancellation.get());
        } finally {
            executor.shutdownNow();
        }

        RequestStatus status = requestRepository.findById(scenario.requestId()).orElseThrow().getStatus();
        if (status == RequestStatus.BOOKED) {
            assertEquals(1, bookingRepository.count());
            assertEquals(QuoteStatus.ACCEPTED, quoteRepository.findById(scenario.quoteId()).orElseThrow().getStatus());
        } else {
            assertEquals(RequestStatus.CANCELLED, status);
            assertEquals(0, bookingRepository.count());
            assertEquals(QuoteStatus.CLOSED, quoteRepository.findById(scenario.quoteId()).orElseThrow().getStatus());
        }
    }

    private int attemptAccept(Account customer, Long quoteId, CountDownLatch start) throws Exception {
        start.await();
        try {
            as(customer, () -> quoteService.accept(quoteId));
            return 1;
        } catch (ApiException exception) {
            if (exception.getStatus().value() != 409) throw exception;
            return 0;
        }
    }

    private int attemptWithdraw(Account provider, Long quoteId, CountDownLatch start) throws Exception {
        start.await();
        try {
            as(provider, () -> quoteService.withdraw(quoteId));
            return 1;
        } catch (ApiException exception) {
            if (exception.getStatus().value() != 409) throw exception;
            return 0;
        }
    }

    private int attemptCancel(Account customer, Long requestId, CountDownLatch start) throws Exception {
        start.await();
        try {
            as(customer, () -> repairRequestService.cancel(requestId));
            return 1;
        } catch (ApiException exception) {
            if (exception.getStatus().value() != 409) throw exception;
            return 0;
        }
    }

    private Scenario createScenario(String prefix) throws Exception {
        Account customer = account(prefix + "-customer@example.test", Role.CUSTOMER);
        Account provider = account(prefix + "-provider@example.test", Role.PROVIDER);
        CustomerProfile profile = new CustomerProfile();
        profile.setName("Sam Patel");
        profile.setEmail(prefix + "-profile@example.test");
        profile.setDescription("Customer in North District");
        profile.setTags(List.of("north-district"));
        profile.setAccount(customer);
        profile = profileRepository.save(profile);
        Long profileId = profile.getId();
        Long requestId = as(customer, () -> repairRequestService.create(new RepairRequestCreateRequest(
                "Leaking kitchen tap", "Kitchen tap leaks at the base", profileId,
                List.of("plumbing"), "North District", LocalDate.now().plusDays(5),
                "42 North District Road", null
        )).id());
        Long quoteId = as(provider, () -> quoteService.create(requestId,
                new QuoteCreateRequest(new BigDecimal("125.00"), LocalDate.now().plusDays(5), "Repair and parts")).id());
        return new Scenario(customer, provider, requestId, quoteId);
    }

    private Account account(String email, Role role) {
        Account account = new Account();
        account.setEmail(email);
        account.setPasswordHash("not-used");
        account.setRole(role);
        return accountRepository.save(account);
    }

    private <T> T as(Account account, java.util.concurrent.Callable<T> action) throws Exception {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                account.getEmail(), "test",
                List.of(new SimpleGrantedAuthority("ROLE_" + account.getRole().name()))
        ));
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContextHolder.setContext(context);
        try {
            return action.call();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    private record Scenario(Account customer, Account provider, Long requestId, Long quoteId) {}
}
