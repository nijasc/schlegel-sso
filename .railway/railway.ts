import { defineRailway, project, service } from 'railway/iac';

export default defineRailway(() => {
    const app = service('schlegel-sso', {
        healthcheck: '/_ktor-svelte/health',
    });

    return project('schlegel-sso', {
        resources: [app],
    });
});
