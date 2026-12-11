package com.marketplace.trading.infrastructure;

import com.marketplace.trading.application.CloseDueAuctions.JobRunRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcJobRunRepository implements JobRunRepository {

    private final JdbcTemplate jdbc;

    public JdbcJobRunRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Long start(String jobName) {
        return jdbc.queryForObject("""
                insert into scheduled_job_run (job_name, started_at, status) values (?, now(), 'RUNNING')
                returning id
                """, Long.class, jobName);
    }

    @Override
    public void finish(Long runId, int claimed, int failed) {
        jdbc.update("""
                update scheduled_job_run set finished_at = now(), claimed_count = ?, failed_count = ?,
                    status = case when ? > 0 then 'FAILED' else 'SUCCESS' end
                where id = ?
                """, claimed, failed, failed, runId);
    }

    @Override
    public List<UUID> recent() {
        return jdbc.queryForList("select id from scheduled_job_run order by started_at desc limit 20", UUID.class);
    }
}
