use super::*;

// Lite build: no onboarding wizard. First run goes straight to the home
// screen; permissions are requested in context by Control Center.
impl State {
    pub(super) fn setup(&mut self, ui: &Launcher, _command: i32) {
        ui.set_setup_waiting(false);
        if ui.get_setup_page() >= 0 {
            ui.set_setup_page(-1);
            self.sync_focus_inner(ui, true);
        }
    }
}
