export function initAccountMenu(onConfiguration) {
    const container = document.getElementById('account-menu');
    const trigger = document.getElementById('account-menu-trigger');
    const panel = document.getElementById('account-menu-panel');
    const configAction = document.getElementById('account-config-action');
    const logoutAction = document.getElementById('account-logout-action');

    function setOpen(open) {
        trigger.setAttribute('aria-expanded', String(open));
        if (open) {
            panel.classList.remove('hidden');
        } else {
            panel.classList.add('hidden');
        }
    }

    trigger.addEventListener('click', () => {
        setOpen(trigger.getAttribute('aria-expanded') !== 'true');
    });

    configAction.addEventListener('click', () => {
        setOpen(false);
        onConfiguration();
    });

    logoutAction.addEventListener('click', () => setOpen(false));

    document.addEventListener('click', event => {
        if (!container.contains(event.target)) setOpen(false);
    });

    document.addEventListener('keydown', event => {
        if (event.key === 'Escape' && trigger.getAttribute('aria-expanded') === 'true') {
            setOpen(false);
            trigger.focus();
        }
    });
}
