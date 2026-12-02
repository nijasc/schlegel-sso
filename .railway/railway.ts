import {defineRailway, postgres, project, service} from 'railway/iac';

export default defineRailway(() => {
    const db = postgres('postgres');

    const app = service('schlegel-sso', {
        healthcheck: '/_ktor-svelte/health',
        env: {
            DATABASE_URL: 'jdbc:postgresql://${{postgres.PGHOST}}:${{postgres.PGPORT}}/${{postgres.PGDATABASE}}',
            DATABASE_USER: db.env.PGUSER,
            DATABASE_PASSWORD: db.env.PGPASSWORD,
        },
    });

    return project('schlegel-sso', {
        resources: [db, app],
    });
});
