import {bucket, defineRailway, postgres, project, ref, service} from 'railway/iac';

export default defineRailway(() => {
    const db = postgres('postgres');
    const avatars = bucket('avatars');

    const app = service('schlegel-sso', {
        healthcheck: '/_ktor-svelte/health',
        env: {
            DATABASE_URL: 'jdbc:postgresql://${{postgres.PGHOST}}:${{postgres.PGPORT}}/${{postgres.PGDATABASE}}',
            DATABASE_USER: db.env.PGUSER,
            DATABASE_PASSWORD: db.env.PGPASSWORD,
            S3_ENDPOINT: ref(avatars, 'ENDPOINT'),
            S3_BUCKET: ref(avatars, 'BUCKET'),
            S3_REGION: ref(avatars, 'REGION'),
            S3_ACCESS_KEY_ID: ref(avatars, 'ACCESS_KEY_ID'),
            S3_SECRET_ACCESS_KEY: ref(avatars, 'SECRET_ACCESS_KEY'),
            PUBLIC_URL: 'https://${{RAILWAY_PUBLIC_DOMAIN}}',
        },
    });

    return project('schlegel-sso', {
        resources: [db, avatars, app],
    });
});
