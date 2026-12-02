package com.wykko.wykko_app_api.service;

import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.wykko.wykko_app_api.annotation.TournamentRequired;
import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.RingDeleteException;
import com.wykko.wykko_app_api.exception.RingNotFoundException;
import com.wykko.wykko_app_api.exception.RingSaveException;
import com.wykko.wykko_app_api.model.dto.CreateRingRequest;
import com.wykko.wykko_app_api.model.dto.PatchRingRequest;
import com.wykko.wykko_app_api.model.entity.Ring;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.repository.RingRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Service 
@RequiredArgsConstructor()
public class RingService {
    private final RingRepository ringRepository;
    private final TournamentRepository tournamentRepository;
    
    @TournamentRequired(readOnly = true)
    public List<Ring> getRingList(Long tournamentId) {
        return ringRepository.findAllByTournamentId(tournamentId);
    }

    @TournamentRequired(readOnly = true)
    public Ring getRing(Long tournamentId, Long id) {
        return findRing(tournamentId, id);
    }
    
    @TournamentRequired
    public Ring createRing(Long tournamentId, CreateRingRequest ringRequest){
        Tournament tournament = tournamentRepository.getReferenceById(tournamentId);
        Ring newRing = Ring.builder()
            .name(ringRequest.name())
            .location(ringRequest.location())
            .tournament(tournament)
            .build();

        try{
            return ringRepository.save(newRing);
        } catch (DataIntegrityViolationException e){
            log.error("Could not save ring {}", ringRequest.toString(), e);
            throw new RingSaveException(e.getMessage(), e);
        }
    }

    @TournamentRequired
    public Ring patchRing(Long tournamentId, Long ringId, PatchRingRequest request) {
        Ring ring = findRing(tournamentId, ringId);
        if (request.name() != null) ring.setName(request.name());
        if (request.location() != null) ring.setLocation(request.location());
        try {
            return ringRepository.saveAndFlush(ring);
        } catch (DataAccessException ex) {
            log.error("Could not save ring {} in tournament {}", ringId, tournamentId, ex);
            throw new RingSaveException("The ring could not be saved", ex);
        }
    }

    @TournamentRequired
    public void deleteRing(Long tournamentId, Long ringId) {
        Ring ring = findRing(tournamentId, ringId);
        try {
            ringRepository.delete(ring);
            ringRepository.flush();
        } catch (DataAccessException ex) {
            if (ex instanceof DataIntegrityViolationException violation
                    && PersistenceConstraints.matches(violation, "events_scoring_ring_check")) {
                throw new EventApiException(409, "RING_DELETE_BLOCKED", "This ring is assigned to an event that has started");
            }
            log.error("Could not delete ring {} in tournament {}", ringId, tournamentId, ex);
            throw new RingDeleteException(ex);
        }
    }

    private Ring findRing(Long tournamentId, Long id) {
        return ringRepository.findByTournamentIdAndId(tournamentId, id).orElseThrow(() -> new RingNotFoundException(id));
    }
}
