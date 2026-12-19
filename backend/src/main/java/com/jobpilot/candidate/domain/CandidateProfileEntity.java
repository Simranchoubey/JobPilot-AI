package com.jobpilot.candidate.domain;

import com.jobpilot.auth.domain.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "candidate_profiles")
public class CandidateProfileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserEntity user;

    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;

    @Column(name = "headline", length = 300)
    private String headline;

    @Column(name = "phone", length = 40)
    private String phone;

    @Column(name = "location_city", length = 120)
    private String locationCity;

    @Column(name = "location_state", length = 120)
    private String locationState;

    @Column(name = "location_country", length = 120)
    private String locationCountry;

    @Enumerated(EnumType.STRING)
    @Column(name = "degree_level", length = 64)
    private DegreeLevel degreeLevel;

    @Column(name = "field_of_study", length = 200)
    private String fieldOfStudy;

    @Column(name = "university", length = 250)
    private String university;

    @Column(name = "graduation_year")
    private Short graduationYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_academic_year", length = 32)
    private AcademicYear currentAcademicYear;

    @Column(name = "cgpa", precision = 4, scale = 2)
    private BigDecimal cgpa;

    @Column(name = "percentage", precision = 5, scale = 2)
    private BigDecimal percentage;

    @Column(name = "experience_years", nullable = false, precision = 4, scale = 1)
    private BigDecimal experienceYears = BigDecimal.ZERO;

    @Column(name = "work_authorization", length = 120)
    private String workAuthorization;

    @Column(name = "portfolio_url", columnDefinition = "text")
    private String portfolioUrl;

    @Column(name = "github_url", columnDefinition = "text")
    private String githubUrl;

    @Column(name = "linkedin_url", columnDefinition = "text")
    private String linkedinUrl;

    @Column(name = "bio", columnDefinition = "text")
    private String bio;

    @Column(name = "internship_available", nullable = false)
    private boolean internshipAvailable;

    @Column(name = "internship_min_duration_months")
    private Short internshipMinDurationMonths;

    @Column(name = "internship_max_duration_months")
    private Short internshipMaxDurationMonths;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected CandidateProfileEntity() {
    }

    public CandidateProfileEntity(UserEntity user, String fullName) {
        this.user = user;
        this.fullName = fullName;
    }

    public UUID getId() {
        return id;
    }

    public UserEntity getUser() {
        return user;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getHeadline() {
        return headline;
    }

    public void setHeadline(String headline) {
        this.headline = headline;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getLocationCity() {
        return locationCity;
    }

    public void setLocationCity(String locationCity) {
        this.locationCity = locationCity;
    }

    public String getLocationState() {
        return locationState;
    }

    public void setLocationState(String locationState) {
        this.locationState = locationState;
    }

    public String getLocationCountry() {
        return locationCountry;
    }

    public void setLocationCountry(String locationCountry) {
        this.locationCountry = locationCountry;
    }

    public DegreeLevel getDegreeLevel() {
        return degreeLevel;
    }

    public void setDegreeLevel(DegreeLevel degreeLevel) {
        this.degreeLevel = degreeLevel;
    }

    public String getFieldOfStudy() {
        return fieldOfStudy;
    }

    public void setFieldOfStudy(String fieldOfStudy) {
        this.fieldOfStudy = fieldOfStudy;
    }

    public String getUniversity() {
        return university;
    }

    public void setUniversity(String university) {
        this.university = university;
    }

    public Short getGraduationYear() {
        return graduationYear;
    }

    public void setGraduationYear(Short graduationYear) {
        this.graduationYear = graduationYear;
    }

    public AcademicYear getCurrentAcademicYear() {
        return currentAcademicYear;
    }

    public void setCurrentAcademicYear(AcademicYear currentAcademicYear) {
        this.currentAcademicYear = currentAcademicYear;
    }

    public BigDecimal getCgpa() {
        return cgpa;
    }

    public void setCgpa(BigDecimal cgpa) {
        this.cgpa = cgpa;
    }

    public BigDecimal getPercentage() {
        return percentage;
    }

    public void setPercentage(BigDecimal percentage) {
        this.percentage = percentage;
    }

    public BigDecimal getExperienceYears() {
        return experienceYears;
    }

    public void setExperienceYears(BigDecimal experienceYears) {
        this.experienceYears = experienceYears;
    }

    public String getWorkAuthorization() {
        return workAuthorization;
    }

    public void setWorkAuthorization(String workAuthorization) {
        this.workAuthorization = workAuthorization;
    }

    public String getPortfolioUrl() {
        return portfolioUrl;
    }

    public void setPortfolioUrl(String portfolioUrl) {
        this.portfolioUrl = portfolioUrl;
    }

    public String getGithubUrl() {
        return githubUrl;
    }

    public void setGithubUrl(String githubUrl) {
        this.githubUrl = githubUrl;
    }

    public String getLinkedinUrl() {
        return linkedinUrl;
    }

    public void setLinkedinUrl(String linkedinUrl) {
        this.linkedinUrl = linkedinUrl;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public boolean isInternshipAvailable() {
        return internshipAvailable;
    }

    public void setInternshipAvailable(boolean internshipAvailable) {
        this.internshipAvailable = internshipAvailable;
    }

    public Short getInternshipMinDurationMonths() {
        return internshipMinDurationMonths;
    }

    public void setInternshipMinDurationMonths(Short internshipMinDurationMonths) {
        this.internshipMinDurationMonths = internshipMinDurationMonths;
    }

    public Short getInternshipMaxDurationMonths() {
        return internshipMaxDurationMonths;
    }

    public void setInternshipMaxDurationMonths(Short internshipMaxDurationMonths) {
        this.internshipMaxDurationMonths = internshipMaxDurationMonths;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
