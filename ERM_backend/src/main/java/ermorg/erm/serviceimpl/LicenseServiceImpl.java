package ermorg.erm.serviceimpl;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import ermorg.erm.dto.response.LicenseRequest;
import ermorg.erm.dto.response.LicenseValidationResponse;
import ermorg.erm.dto.riskDTO.LicenseResponseDTO;
import ermorg.erm.model.License;
import ermorg.erm.model.Organization;
import ermorg.erm.repository.LicenseRepository;
import ermorg.erm.repository.OrganizationRepository;
import ermorg.erm.service.ILicenseService;
import ermorg.erm.util.mapper.LicenseMapper;
import ermorg.erm.util.mapper.LicenseStatus;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LicenseServiceImpl implements ILicenseService{
	
	private final LicenseRepository licenseRepository;
	private final OrganizationRepository organizationRepository;
	
	@Override
	public LicenseResponseDTO getActiveLicense(Long orgId) {

		License license = licenseRepository
				.findFirstByOrganizationIdAndStatusInOrderByIdDesc(orgId, List.of(LicenseStatus.ACTIVE, LicenseStatus.GRACE))
		        .orElseThrow(() -> new RuntimeException("Active license not found for organization " + orgId));

		    return LicenseMapper.toDTO(license);
	}
	
	@Override
	public boolean isLicenseValid(LicenseResponseDTO license) {

	    LocalDate today = LocalDate.now();

	    if (license == null || license.getStartDate() == null || license.getEndDate() == null || license.getStatus() == null) {
	        return false;
	    }
	    if (today.isBefore(license.getStartDate())) {
		return false;
	    }
	    if (!LicenseStatus.ACTIVE.name().equalsIgnoreCase(license.getStatus())
				&& !LicenseStatus.GRACE.name().equalsIgnoreCase(license.getStatus())) {
		return false;
	    }
	    int graceDays = license.getGracePeriodDays() == null ? 0 : Math.max(license.getGracePeriodDays(), 0);
	    LocalDate graceEnd = license.getEndDate().plusDays(graceDays);
	    return !today.isAfter(graceEnd);
	}
	
	@Override
	public LicenseValidationResponse validateLicense(Long orgId) {

	    LicenseResponseDTO license = getActiveLicense(orgId);

	    LocalDate today = LocalDate.now();

	    boolean isValid = isLicenseValid(license);

	    boolean inGrace = false;
	    int daysRemaining = 0;

	    if (today.isAfter(license.getEndDate())) {
	        LocalDate graceEnd = license.getEndDate()
	                .plusDays(license.getGracePeriodDays() == null ? 0 : Math.max(license.getGracePeriodDays(), 0));
	        inGrace = !today.isAfter(graceEnd);
	        if (inGrace) {
	            daysRemaining = (int) ChronoUnit.DAYS.between(today, graceEnd);
	        }
	    } else {
	        daysRemaining = (int) ChronoUnit.DAYS.between(today, license.getEndDate());
	    }

	    return LicenseValidationResponse.builder()
	            .valid(isValid)
	            .status(license.getStatus())
	            .endDate(license.getEndDate())
	            .daysRemaining(Math.max(daysRemaining, 0))
	            .inGracePeriod(inGrace)
	            .build();
	}

	@Override
	public LicenseResponseDTO createLicense(LicenseRequest request) {

		Organization organization = organizationRepository.findById(request.getOrganizationId())
				.orElseThrow(() -> new RuntimeException("Organization not found"));
		
		// deactivate old license
		licenseRepository.findByOrganizationIdAndStatusIn(request.getOrganizationId(),
				List.of(LicenseStatus.ACTIVE, LicenseStatus.GRACE))
		        .ifPresent(old -> {
		            old.setStatus(LicenseStatus.EXPIRED);
		            licenseRepository.save(old);
		        });
		
		License license = new License();
		license.setOrganization(organization);
		license.setPlanType(request.getPlanType());
		license.setStartDate(request.getStartDate());
		license.setEndDate(request.getEndDate());
		license.setGracePeriodDays(request.getGracePeriodDays());
		license.setAutoRenew(request.getAutoRenew());
		license.setStatus(LicenseStatus.ACTIVE);
		license.setCreatedDate(LocalDate.now());
		license.setUpdateDate(LocalDate.now());
		License saved = licenseRepository.save(license);

	    return LicenseMapper.toDTO(saved); 
	}

	@Override
	public License updateLicense(Long licenseId, LicenseRequest request) {
		License license = licenseRepository.findById(licenseId)
	            .orElseThrow(() -> new RuntimeException("License not found"));

	    license.setPlanType(request.getPlanType());
	    license.setStartDate(request.getStartDate());
	    license.setEndDate(request.getEndDate());
	    license.setGracePeriodDays(request.getGracePeriodDays());
	    license.setAutoRenew(request.getAutoRenew());
	    license.setUpdateDate(LocalDate.now());

	    return licenseRepository.save(license);
	}
}
