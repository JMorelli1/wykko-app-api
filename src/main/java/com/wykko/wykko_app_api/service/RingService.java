package com.wykko.wykko_app_api.service;

import java.util.Comparator;
import java.util.List;

import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.wykko.wykko_app_api.exception.RingNotFoundException;
import com.wykko.wykko_app_api.exception.RingSaveException;
import com.wykko.wykko_app_api.model.dto.CreateRingRequest;
import com.wykko.wykko_app_api.model.entity.Ring;
import com.wykko.wykko_app_api.repository.RingRepository;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor()
public class RingService {
    private static Logger logger = LoggerFactory.getLogger(RingService.class);
    private final RingRepository ringRepository;
    private final TournamentRepository tournamentRepository;
    
    @Transactional(readOnly = true)
    public List<Ring> getRingList(Long tournamentId) {
         return ringRepository.findAllByTournamentId(tournamentId);
    }

    @Transactional(readOnly = true)
    public Ring getRing(Long tournamentId, Long id) {
        return ringRepository.findByTournamentIdAndId(tournamentId, id).orElseThrow(() -> new RingNotFoundException(id));
    }
    
    @Transactional
    public Ring createRing(Long tournamentId, CreateRingRequest ringRequest){
        Tournament tournament = tournamentRepository.findById(tournamentId).orElseThrow(() -> new TournamentNotFoundException(tournamentId));
        Ring newRing = Ring.builder()
            .name(ringRequest.name())
            .location(ringRequest.location())
            .tournament(tournament)
            .build();

        try{
            return ringRepository.save(newRing);
        } catch (Error e){
            logger.error("Could not save ring %s", newRing.toString(), e);
            throw new RingSaveException(e.getMessage(), e);
        }
    }
}
