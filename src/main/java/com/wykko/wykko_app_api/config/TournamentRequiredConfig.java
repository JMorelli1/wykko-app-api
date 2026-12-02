package com.wykko.wykko_app_api.config;

import com.wykko.wykko_app_api.annotation.TournamentRequired;
import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.TournamentConflictException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.enums.TournamentStatus;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import java.lang.reflect.UndeclaredThrowableException;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.AopUtils;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.core.Ordered;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(proxyBeanMethods = false)
class TournamentRequiredConfig {
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor tournamentRequiredAdvisor(ObjectProvider<TournamentRepository> tournaments,
            ObjectProvider<PlatformTransactionManager> transactionManager) {
        MethodInterceptor guard = invocation -> {
            var method = AopUtils.getMostSpecificMethod(invocation.getMethod(), invocation.getThis().getClass());
            TournamentRequired required = method.getAnnotation(TournamentRequired.class);
            Long tournamentId = (Long) invocation.getArguments()[required.tournamentIdArgument()];
            var transaction = new TransactionTemplate(transactionManager.getObject());
            transaction.setReadOnly(required.readOnly());

            return transaction.execute(status -> {
                var repository = tournaments.getObject();
                var found = required.readOnly() ? repository.findById(tournamentId) : repository.findForUpdate(tournamentId);
                var tournament = found.orElseThrow(() -> missingTournament(tournamentId, required));
                if (!required.readOnly() && tournament.getStatus() == TournamentStatus.CLOSED) {
                    throw new TournamentConflictException("TOURNAMENT_CLOSED", "This tournament is closed.");
                }
                return proceed(invocation);
            });
        };

        var advisor = new DefaultPointcutAdvisor(new AnnotationMatchingPointcut(null, TournamentRequired.class), guard);
        // Start the annotated transaction before any class-level transaction advice.
        advisor.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return advisor;
    }

    private static RuntimeException missingTournament(Long tournamentId, TournamentRequired required) {
        if (required.eventNotFoundOnMissingTournament()) {
            return new EventApiException(404, "EVENT_NOT_FOUND", "Event not found in the selected tournament");
        }
        return new TournamentNotFoundException(tournamentId);
    }

    private static Object proceed(MethodInvocation invocation) {
        try {
            return invocation.proceed();
        } catch (RuntimeException | Error ex) {
            throw ex;
        } catch (Throwable ex) {
            throw new UndeclaredThrowableException(ex);
        }
    }
}
