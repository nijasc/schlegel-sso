import { goto } from '$app/navigation';
import { afterLogin, currentUser, type CurrentProfile } from '#api';
import { routes } from '#routes';

export function nextTarget(fallback = routes.profile()): string {
    return afterLogin(fallback);
}

export function leave(path: string): Promise<void> | void {
    if (path.startsWith('/oauth/')) {
        location.assign(path);
        return;
    }
    return goto(path);
}

export function continueAs(user: CurrentProfile): Promise<void> | void {
    currentUser.set(user);
    const next = afterLogin('');
    if (!user.setupComplete) return goto(next ? `${routes.setup()}?next=${encodeURIComponent(next)}` : routes.setup());
    return leave(next || routes.profile());
}

export async function requireUser(): Promise<CurrentProfile | null> {
    const user = await currentUser.load();
    if (!user) {
        await goto(routes.home());
        return null;
    }
    if (!user.setupComplete) {
        await goto(routes.setup());
        return null;
    }
    return user;
}

export async function copy(text: string): Promise<void> {
    await navigator.clipboard.writeText(text);
}
