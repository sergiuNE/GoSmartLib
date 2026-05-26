package edu.ap.spring_backend.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import edu.ap.spring_backend.dao.LendingRepository;
import edu.ap.spring_backend.dao.SchoolItemCopyRepository;
import edu.ap.spring_backend.dao.SchoolRepository;
import edu.ap.spring_backend.dao.UserRepository;
import edu.ap.spring_backend.dto.CampusAvailabilityDTO;
import edu.ap.spring_backend.dto.LendingDTO;
import edu.ap.spring_backend.dto.LendingRequestDTO;
import edu.ap.spring_backend.exception.EntityNotFoundException;
import edu.ap.spring_backend.jpa.Campus;
import edu.ap.spring_backend.jpa.Genre;
import edu.ap.spring_backend.jpa.Item;
import edu.ap.spring_backend.jpa.Lending;
import edu.ap.spring_backend.jpa.SchoolClass;
import edu.ap.spring_backend.jpa.SchoolItemCopy;
import edu.ap.spring_backend.jpa.User;
import edu.ap.spring_backend.dto.ItemDTO;
import edu.ap.spring_backend.mappers.ItemMapper;
import edu.ap.spring_backend.util.SchoolYearUtil;

@Service
public class LendingService {

    private final LendingRepository lendingRepository;
    private final UserRepository userRepository;
    private final SchoolItemCopyRepository copyRepository;
    private final SchoolRepository schoolRepository;
    private final ItemMapper itemMapper;
    private final SmartschoolNotificationService notificationService;

    public LendingService(LendingRepository repository,
            UserRepository userRepository,
            SchoolItemCopyRepository copyRepository,
            SchoolRepository schoolRepository,
            ItemMapper itemMapper,
            SmartschoolNotificationService notificationService) {
        this.lendingRepository   = repository;
        this.userRepository      = userRepository;
        this.copyRepository      = copyRepository;
        this.schoolRepository    = schoolRepository;
        this.itemMapper          = itemMapper;
        this.notificationService = notificationService;
    }

    private String getBorrowerName(Lending lending) {
        if (lending.getSnapBookTitle() == null && lending.getBorrower() == null) return null;
        if (lending.getBorrower() == null) return null;
        return lending.getBorrower().getEmail();
    }

    private Long getItemId(Lending lending) {
        if (lending.getBook() == null || lending.getBook().getItem() == null) {
            return null;
        }
        return lending.getBook().getItem().getId();
    }

    public List<LendingDTO> getAll() {
        return lendingRepository.findAll().stream()
                .map(this::toDTO)
                .toList();
    }

    public LendingDTO addLending(LendingRequestDTO request) {
        Lending lending = new Lending();

        User borrower = userRepository.findById(request.borrowerId())
                .orElseThrow(EntityNotFoundException::new);
        if (borrower.getDeletionRequestedAt() != null) {
            throw new IllegalStateException("Cannot lend to a user with a pending deletion request");
        }

        SchoolItemCopy copy = copyRepository.findByBarcode(request.copyBarcode()).orElseThrow();

        lending.setBorrower(borrower);
        lending.setBook(copy);
        lending.setSchool(schoolRepository.findById(request.schoolId()).orElseThrow());
        lending.setLendingDate(request.lendingDate());
        lending.setReturnDate(request.returnDate());
        lending.setReturned(false);
        lending.setDateReturned(null);
        lending.setExtended(false);

        fillSnapshot(lending, borrower, copy);

        Lending saved = lendingRepository.save(lending);

        // Notify borrower that the book has been lent
        sendLendingConfirmation(borrower, saved);

        return toDTO(saved);
    }

    void fillSnapshot(Lending lending, User user, SchoolItemCopy copy) {
        List<SchoolClass> classes = user != null ? user.getClasses() : List.of();
        if (!classes.isEmpty()) {
            lending.setSnapClassName(classes.get(0).getClassName());
        }

        Campus campus = copy.getCampus();
        if (campus != null) {
            lending.setSnapCampusId(campus.getId());
            lending.setSnapCampusName(campus.getName());
        }

        lending.setSnapSchoolYear(SchoolYearUtil.determineSchoolYear(lending.getLendingDate()));

        Item item = copy.getItem();
        if (item != null) {
            lending.setSnapBookTitle(item.getTitle());
            lending.setSnapBookIsbn(item.getIsbn());
            if (item.getReadingLevel() != null) {
                lending.setSnapReadingLevel(item.getReadingLevel().getName());
            }
            Set<Genre> genres = item.getGenres();
            if (genres != null && !genres.isEmpty()) {
                lending.setSnapBookGenre(genres.iterator().next().getName());
            }
        }
    }

    public LendingDTO updateLending(Long id, LendingDTO dto) {
        Lending lending = lendingRepository.findById(id).orElseThrow(EntityNotFoundException::new);

        boolean wasReturned = lending.isReturned();
        lending.setReturned(dto.returned());
        lending.setDateReturned(
                dto.dateReturned() != null
                        ? java.time.LocalDate.parse(dto.dateReturned().substring(0, 10))
                        : null);

        Lending saved = lendingRepository.save(lending);

        // If the book was just marked as returned, send the appropriate notification
        if (!wasReturned && saved.isReturned()) {
            sendReturnNotification(saved);
        }

        return toDTO(saved);
    }

    public void deleteLending(Long id) {
        lendingRepository.deleteById(id);
    }

    public LendingDTO getById(Long id) {
        return lendingRepository.findById(id)
                .map(this::toDTO)
                .orElseThrow(EntityNotFoundException::new);
    }

    public List<LendingDTO> getBySchool(Long id) {
        return lendingRepository.findBySchool_Id(id).stream()
                .map(this::toDTO)
                .toList();
    }

    public LendingDTO extendLending(Long id) {
        Lending lending = lendingRepository.findById(id)
            .orElseThrow(EntityNotFoundException::new);

        int maxExtends = lending.getSchool().getMaxExtends();

        if (lending.getExtendCount() >= maxExtends) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Maximum aantal verlengingen (" + maxExtends + ") bereikt"
            );
        }

        lending.setReturnDate(
            lending.getReturnDate().plusDays(lending.getSchool().getExtendPeriodDays())
        );
        lending.setExtendCount(lending.getExtendCount() + 1);
        lending.setExtended(true);

        Lending saved = lendingRepository.save(lending);

        // Notify borrower of the extension
        sendExtensionConfirmation(saved.getBorrower(), saved);

        return toDTO(saved);
    }

    public List<LendingDTO> getAllByUser(String email) {
        return lendingRepository.findByBorrowerEmail(email).stream()
                .map(this::toDTO)
                .toList();
    }

    public List<LendingDTO> getAllByUserId(Long userId) {
        return lendingRepository.findByBorrower_Id(userId).stream()
                .map(this::toDTO)
                .toList();
    }

    public List<LendingDTO> getLendingsByBookId(Long bookId) {
        return lendingRepository.findByBook_Item_Id(bookId).stream()
                .map(this::toDTO)
                .toList();
    }

    public List<CampusAvailabilityDTO> getEarliestAvailabilityPerCampusByBookId(Long bookId) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.of("nl", "BE"));
        Map<String, LocalDate> earliest = new HashMap<>();

        for (Lending lending : lendingRepository.findByBook_Item_IdAndReturnedFalse(bookId)) {
            Campus campusObj = lending.getBook().getCampus();
            String campus = campusObj != null ? campusObj.getName() : "Geen locatie";
            LocalDate date = lending.getReturnDate();
            if (!earliest.containsKey(campus) || date.isBefore(earliest.get(campus))) {
                earliest.put(campus, date);
            }
        }
        return earliest.entrySet().stream()
                .map(e -> new CampusAvailabilityDTO(e.getKey(), e.getValue().format(formatter)))
                .toList();
    }

    private LendingDTO toDTO(Lending lending) {
        return new LendingDTO(
                lending.getId(),
                getBorrowerName(lending),
                lending.getBorrower() != null
                        ? lending.getBorrower().getId().longValue()
                        : null,
                lending.getBook().getItem().getTitle(),
                lending.getBook().getItem().getAuthor(),
                getItemId(lending),
                lending.getSchool().getId(),
                lending.getLendingDate().toString(),
                lending.getReturnDate().toString(),
                lending.getDateReturned() != null
                        ? lending.getDateReturned().toString()
                        : null,
                lending.isReturned(),
                lending.getBook().getBarcode(),
                lending.isReturned(),
                lending.getExtendCount()
        );
    }

    public Optional<ItemDTO> getMostBorrowedThisMonth(Long schoolId) {
        LocalDate start = LocalDate.now().withDayOfMonth(1);
        LocalDate end = LocalDate.now();
        return lendingRepository.findMostBorrowedThisMonth(schoolId, start, end)
            .map(itemMapper::toItemDTO);
    }

    public Optional<ItemDTO> getLastBorrowedBook(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(EntityNotFoundException::new);
        return lendingRepository.findTopByBorrower_IdOrderByLendingDateDesc(user.getId())
            .map(l -> itemMapper.toItemDTO(l.getBook().getItem()));
    }

    private void sendLendingConfirmation(User borrower, Lending lending) {
        if (borrower == null) return;
        String title   = lending.getBook().getItem().getTitle();
        String desc    = String.format("Uitgeleend tot %s.", lending.getReturnDate());
        String msgBody = String.format(
                "Beste %s, het boek \"%s\" is uitgeleend tot %s. Met vriendelijke groeten, De bibliotheek GoSmartLib",
                displayName(borrower),
                lending.getBook().getItem().getTitle(),
                lending.getReturnDate());

        notificationService.sendNotificationAndMessage(
                borrower,
                title, desc, null,
                title, msgBody);
    }

    private void sendExtensionConfirmation(User borrower, Lending lending) {
        if (borrower == null) return;
        String title   = lending.getBook().getItem().getTitle();
        String desc    = String.format("Uitlening verlengd tot %s.", lending.getReturnDate());
        String msgBody = String.format(
                "Beste %s, de uitlening van \"%s\" is verlengd tot %s. Met vriendelijke groeten, De bibliotheek GoSmartLib",
                displayName(borrower),
                lending.getBook().getItem().getTitle(),
                lending.getReturnDate());

        notificationService.sendNotificationAndMessage(
                borrower,
                title, desc, null,
                title, msgBody);
    }

    private void sendReturnNotification(Lending lending) {
        User borrower = lending.getBorrower();
        if (borrower == null) return;

        boolean onTime = !lending.getReturnDate().isBefore(lending.getDateReturned());

        String title, desc, msgBody;
        if (onTime) {
            title   = lending.getBook().getItem().getTitle();
            desc    = "Teruggebracht. Bedankt!";
            msgBody = String.format(
                    "Beste %s, bedankt. Het boek \"%s\" is op tijd teruggebracht. Met vriendelijke groeten, De bibliotheek GoSmartLib",
                    displayName(borrower),
                    lending.getBook().getItem().getTitle());
        } else {
            title   = lending.getBook().getItem().getTitle();
            desc    = String.format("Te laat teruggebracht (uiterste datum %s).", lending.getReturnDate());
            msgBody = String.format(
                    "Beste %s, het boek \"%s\" is te laat teruggebracht. Uiterste datum was %s. Met vriendelijke groeten, De bibliotheek GoSmartLib",
                    displayName(borrower),
                    lending.getBook().getItem().getTitle(),
                    lending.getReturnDate());
        }

        notificationService.sendNotificationAndMessage(
                borrower,
                title, desc, null,
                title, msgBody);
    }

    private String displayName(User user) {
        if (user == null) return "Gebruiker";
        return user.getFirstName() != null
                ? user.getFirstName() + " " + user.getName()
                : user.getName();
    }
}