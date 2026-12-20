package com.atomsai.callcenter.service;

import com.atomsai.callcenter.dto.DashboardResponseDTO;
import com.atomsai.callcenter.dto.StatsResponseDTO;
import com.atomsai.callcenter.model.Agent;
import com.atomsai.callcenter.model.AgentStatus;
import com.atomsai.callcenter.model.Call;
import com.atomsai.callcenter.model.CallEndReason;
import com.atomsai.callcenter.repository.AgentRepository;
import com.atomsai.callcenter.repository.CallRepository;
import com.atomsai.callcenter.repository.EventRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatsService {

    private static final int RECENT_CALL_LIMIT = 10;
    private static final Duration SLA_THRESHOLD = Duration.ofSeconds(20);

    private final CallRepository callRepository;
    private final AgentRepository agentRepository;
    private final EventRepository eventRepository;

    public StatsService(
            CallRepository callRepository,
            AgentRepository agentRepository,
            EventRepository eventRepository) {
        this.callRepository = callRepository;
        this.agentRepository = agentRepository;
        this.eventRepository = eventRepository;
    }

    @Transactional(readOnly = true)
    public StatsResponseDTO getStats(String runId) {
        return calculateStats(
                callRepository.findByRunId(runId),
                agentRepository.findByRunId(runId));
    }

    @Transactional(readOnly = true)
    public DashboardResponseDTO getDashboard(String runId) {
        List<Call> calls = callRepository.findByRunId(runId);
        List<Agent> agents = agentRepository.findByRunId(runId);
        Instant asOf = eventRepository.findLatestOccurredAt(runId).orElse(null);

        List<DashboardResponseDTO.WaitingCall> waitingCalls = calls.stream()
                .filter(call -> call.answeredAt() == null && call.endedAt() == null)
                .sorted(Comparator.comparing(
                                Call::queuedAt,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Call::callId))
                .map(call -> new DashboardResponseDTO.WaitingCall(
                        call.callId(),
                        call.caller(),
                        call.queue(),
                        call.queuedAt(),
                        waitSeconds(call.queuedAt(), asOf)))
                .toList();

        Comparator<Call> recentOrder = Comparator
                .comparing(
                        StatsService::latestActivityAt,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Call::callId);
        List<DashboardResponseDTO.RecentCall> recentCalls = calls.stream()
                .sorted(recentOrder)
                .limit(RECENT_CALL_LIMIT)
                .map(StatsService::toRecentCall)
                .toList();

        return new DashboardResponseDTO(
                runId,
                asOf,
                calculateStats(calls, agents),
                waitingCalls,
                agents.stream().map(StatsService::toAgentSummary).toList(),
                recentCalls);
    }

    private static StatsResponseDTO calculateStats(List<Call> calls, List<Agent> agents) {
        long answered = calls.stream().filter(call -> call.answeredAt() != null).count();
        long abandoned = calls.stream()
                .filter(call -> call.answeredAt() == null
                        && call.endReason() == CallEndReason.ABANDONED)
                .count();
        long inProgress = calls.stream()
                .filter(call -> call.answeredAt() != null && call.endedAt() == null)
                .count();
        long waiting = calls.stream()
                .filter(call -> call.answeredAt() == null && call.endedAt() == null)
                .count();

        List<Call> answeredWithQueueTime = calls.stream()
                .filter(call -> call.answeredAt() != null && call.queuedAt() != null)
                .toList();
        double averageWaitSeconds = answeredWithQueueTime.stream()
                .mapToDouble(call -> secondsBetween(call.queuedAt(), call.answeredAt()))
                .average()
                .orElse(0.0);
        long withinSla = answeredWithQueueTime.stream()
                .filter(call -> Duration.between(call.queuedAt(), call.answeredAt())
                        .compareTo(SLA_THRESHOLD) <= 0)
                .count();
        long slaDenominator = answered + abandoned;
        double slaPercent = slaDenominator == 0
                ? 0.0
                : withinSla * 100.0 / slaDenominator;

        return new StatsResponseDTO(
                calls.size(),
                answered,
                abandoned,
                inProgress,
                waiting,
                roundOneDecimal(averageWaitSeconds),
                roundOneDecimal(slaPercent),
                countAgentsByStatus(agents));
    }

    private static StatsResponseDTO.AgentCounts countAgentsByStatus(List<Agent> agents) {
        long available = 0;
        long onCall = 0;
        long onBreak = 0;
        long offline = 0;

        for (Agent agent : agents) {
            AgentStatus status = agent.status();
            if (status == null) {
                continue;
            }
            switch (status) {
                case AVAILABLE -> available++;
                case ON_CALL -> onCall++;
                case BREAK -> onBreak++;
                case OFFLINE -> offline++;
            }
        }

        return new StatsResponseDTO.AgentCounts(available, onCall, onBreak, offline);
    }

    private static DashboardResponseDTO.AgentSummary toAgentSummary(Agent agent) {
        return new DashboardResponseDTO.AgentSummary(
                agent.agentId(),
                agent.name(),
                agent.status() == null ? null : agent.status().value());
    }

    private static DashboardResponseDTO.RecentCall toRecentCall(Call call) {
        return new DashboardResponseDTO.RecentCall(
                call.callId(),
                call.caller(),
                call.queue(),
                call.agentId(),
                call.queuedAt(),
                call.answeredAt(),
                call.endedAt(),
                outcome(call));
    }

    private static String outcome(Call call) {
        if (call.endReason() != null) {
            return call.endReason().value();
        }
        if (call.endedAt() != null) {
            return "ended";
        }
        return call.answeredAt() != null ? "in_progress" : "waiting";
    }

    private static Instant latestActivityAt(Call call) {
        Instant latest = call.queuedAt();
        if (call.answeredAt() != null && (latest == null || call.answeredAt().isAfter(latest))) {
            latest = call.answeredAt();
        }
        if (call.endedAt() != null && (latest == null || call.endedAt().isAfter(latest))) {
            latest = call.endedAt();
        }
        return latest;
    }

    private static Long waitSeconds(Instant queuedAt, Instant asOf) {
        return queuedAt == null || asOf == null
                ? null
                : Duration.between(queuedAt, asOf).getSeconds();
    }

    private static double secondsBetween(Instant start, Instant end) {
        Duration duration = Duration.between(start, end);
        return duration.getSeconds() + duration.getNano() / 1_000_000_000.0;
    }

    private static double roundOneDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
