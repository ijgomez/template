package org.myorganization.template.webapp.controller;

import java.util.List;
import java.util.Set;

import org.myorganization.template.webapp.security.AuthenticatedUser;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.ProfileService;
import org.myorganization.template.domain.criteria.ProfileCriteria;
import org.myorganization.template.domain.dto.ProfileDTO;
import org.myorganization.template.domain.dto.ProfileRefDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.entity.Profile_;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link ProfileController}.
 */
@RestController
@RequiredArgsConstructor
public class ProfileControllerImpl implements ProfileController {

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of(BaseEntity_.ID, Profile_.NAME, Profile_.DESCRIPTION, BaseEntity_.CREATED_AT, BaseEntity_.LAST_MODIFIED_AT);

    private final ProfileService profileService;

    @Override
    public ResponseEntity<List<ProfileRefDTO>> findAllReferences() {
        List<ProfileRefDTO> references = profileService.findAllReferences();
        return ResponseEntity.ok(references);
    }

    @Override
    public ResponseEntity<Page<ProfileDTO>> findBy(
            String name,
            Pageable pageable) {
        ProfileCriteria criteria = new ProfileCriteria(name);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        Page<ProfileDTO> page = profileService.findByCriteria(criteria);
        return ResponseEntity.ok(page);
    }

    @Override
    public ResponseEntity<Long> countBy(String name) {
        ProfileCriteria criteria = new ProfileCriteria(name);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        long total = profileService.countByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

    @Override
    public ResponseEntity<ProfileDTO> create(ProfileDTO dto) {
        ProfileDTO created = profileService.create(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Override
    public ResponseEntity<ProfileDTO> findById(Long id) {
        ProfileDTO dto = profileService.findById(id);
        return ResponseEntity.ok(dto);
    }

    @Override
    public ResponseEntity<ProfileDTO> update(Long id, ProfileDTO dto) {
        ProfileDTO updated = profileService.update(id, dto);
        return ResponseEntity.ok(updated);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        profileService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<byte[]> export(
            String name,
            Pageable pageable,
            CsvContext ctx) {
        ProfileCriteria criteria = new ProfileCriteria(name);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return CsvResponse.of(profileService.exportCsv(criteria, ctx), "profiles");
    }
}
