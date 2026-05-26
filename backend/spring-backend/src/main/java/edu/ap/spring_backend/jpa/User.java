package edu.ap.spring_backend.jpa;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import java.time.LocalDateTime;

@Entity
@Table(name = "user")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "smartschool_access_token", columnDefinition = "TEXT")
    private String smartschoolAccessToken;

    @Column(name = "smartschool_refresh_token_ss")
    private String smartschoolRefreshToken;
    
    @Column(unique = true, nullable = false, name = "email")
    private String email;
    
    @Column(nullable = true, name = "password")
    private String password;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, name = "role")
    private Role role;
    
    @Column(name = "student_number")
    private String studentNumber;
    
    @ManyToMany(fetch = FetchType.EAGER, mappedBy = "users")
    private List<SchoolClass> classes = new ArrayList<>();

    @Column(name = "smartschool_username", unique = true)
    private String smartschoolUsername;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_id")
    private School school;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "user_favorite_books", joinColumns = @JoinColumn(name = "user_id"), inverseJoinColumns = @JoinColumn(name = "item_id"))
    private List<Item> favoriteBooks = new ArrayList<>();
    
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "user_wishlisted_books", joinColumns = @JoinColumn(name = "user_id"), inverseJoinColumns = @JoinColumn(name = "item_id"))
    private List<Item> wishlistedBooks = new ArrayList<>();

    @Column(name = "items_borrowed")
    private Integer itemsBorrowed = 0;

    @Column(name = "deletion_requested_at")
    private LocalDateTime deletionRequestedAt;

    /**
     * Refresh token for session persistence and future OAuth implementation.
     * Enables "stay logged in" and token refresh without re-authentication.
     */
    @Column(name = "refresh_token")
    private String refreshToken;

    public User() {}
    
    /**
     * Constructor for creating admin users.
     * @param name user's last name
     * @param email user's unique email address
     * @param password encrypted password
     * @param role user role (ADMIN, LEERLING, LEERKRACHT or BEHEERDER)
     */
    public User(String name, String email, String password, Role role) {
        this.email = email;
        this.password = password;
        this.role = role;
    }
    
    public Integer getId() { return id; }
    public String getEmail() { return email; }
    public String getPassword() { return password; }
    public Role getRole() { return role; }
    public String getStudentNumber() { return studentNumber; }
    public List<SchoolClass> getClasses() { return classes; }
    public School getSchool() { return school; }
    public String getSmartschoolUsername() { return smartschoolUsername; }
    public String getRefreshToken() { return refreshToken; }
    public List<Item> getFavoriteBooks() { return favoriteBooks; }
    public List<Item> getWishlistedBooks() { return wishlistedBooks; }
    public Integer getItemsBorrowed() { return itemsBorrowed; }
    public LocalDateTime getDeletionRequestedAt() { return deletionRequestedAt; }
    public String getSmartschoolAccessToken() { return smartschoolAccessToken; }
    public String getSmartschoolRefreshToken() { return smartschoolRefreshToken; }

    public void setEmail(String email) { this.email = email; }
    public void setPassword(String password) { this.password = password; }
    public void setRole(Role role) { this.role = role; }
    public void setStudentNumber(String studentNumber) { this.studentNumber = studentNumber; }
    public void setClass(List<SchoolClass> classes) { this.classes = classes; }
    public void setSchool(School school) { this.school = school; }
    public void setSmartschoolUsername(String smartschoolUsername) { this.smartschoolUsername = smartschoolUsername; }
    public void setRefreshToken(String refreshToken) { this.refreshToken = refreshToken; }
    public void setFavoriteBooks(List<Item> favoriteBooks) { this.favoriteBooks = favoriteBooks; }
    public void setWishlistedBooks(List<Item> wishlistedBooks) { this.wishlistedBooks = wishlistedBooks; }
    public void setItemsBorrowed(Integer itemsBorrowed) { this.itemsBorrowed = itemsBorrowed; }
    public void setDeletionRequestedAt(LocalDateTime deletionRequestedAt) { this.deletionRequestedAt = deletionRequestedAt; }
    public void setSmartschoolAccessToken(String t) { this.smartschoolAccessToken = t; }
    public void setSmartschoolRefreshToken(String t) { this.smartschoolRefreshToken = t; }
}