package com.jobpilot.candidate.domain;

import com.jobpilot.auth.domain.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "job_preferences")
public class JobPreferenceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserEntity user;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "desired_roles", nullable = false, columnDefinition = "text[]")
    private List<String> desiredRoles = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "preferred_locations", nullable = false, columnDefinition = "text[]")
    private List<String> preferredLocations = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "work_modes", nullable = false, columnDefinition = "text[]")
    private List<String> workModes = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "employment_types", nullable = false, columnDefinition = "text[]")
    private List<String> employmentTypes = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "experience_levels", nullable = false, columnDefinition = "text[]")
    private List<String> experienceLevels = new ArrayList<>();

    @Column(name = "min_salary", precision = 14, scale = 2)
    private BigDecimal minSalary;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "salary_currency", length = 3, columnDefinition = "char(3)")
    private String salaryCurrency = "INR";

    @Column(name = "open_to_relocation", nullable = false)
    private boolean openToRelocation;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "excluded_companies", nullable = false, columnDefinition = "text[]")
    private List<String> excludedCompanies = new ArrayList<>();

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected JobPreferenceEntity() {
    }

    public JobPreferenceEntity(UserEntity user) {
        this.user = user;
    }

    public UUID getId() {
        return id;
    }

    public UserEntity getUser() {
        return user;
    }

    public List<String> getDesiredRoles() {
        return desiredRoles;
    }

    public void setDesiredRoles(List<String> desiredRoles) {
        this.desiredRoles = new ArrayList<>(desiredRoles);
    }

    public List<String> getPreferredLocations() {
        return preferredLocations;
    }

    public void setPreferredLocations(List<String> preferredLocations) {
        this.preferredLocations = new ArrayList<>(preferredLocations);
    }

    public List<String> getWorkModes() {
        return workModes;
    }

    public void setWorkModes(List<String> workModes) {
        this.workModes = new ArrayList<>(workModes);
    }

    public List<String> getEmploymentTypes() {
        return employmentTypes;
    }

    public void setEmploymentTypes(List<String> employmentTypes) {
        this.employmentTypes = new ArrayList<>(employmentTypes);
    }

    public List<String> getExperienceLevels() {
        return experienceLevels;
    }

    public void setExperienceLevels(List<String> experienceLevels) {
        this.experienceLevels = new ArrayList<>(experienceLevels);
    }

    public BigDecimal getMinSalary() {
        return minSalary;
    }

    public void setMinSalary(BigDecimal minSalary) {
        this.minSalary = minSalary;
    }

    public String getSalaryCurrency() {
        return salaryCurrency;
    }

    public void setSalaryCurrency(String salaryCurrency) {
        this.salaryCurrency = salaryCurrency;
    }

    public boolean isOpenToRelocation() {
        return openToRelocation;
    }

    public void setOpenToRelocation(boolean openToRelocation) {
        this.openToRelocation = openToRelocation;
    }

    public List<String> getExcludedCompanies() {
        return excludedCompanies;
    }

    public void setExcludedCompanies(List<String> excludedCompanies) {
        this.excludedCompanies = new ArrayList<>(excludedCompanies);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
