"""Run against a dedicated loopback development server with a local test mailbox."""
import os
import secrets
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo
from pathlib import Path
from playwright.sync_api import sync_playwright


def exercise(page):
    page.set_default_timeout(15000)
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.on("dialog", lambda dialog: dialog.accept())
    page.goto("http://127.0.0.1:" + str(int(os.getenv("TEST_PORT", "8080"))))

    def click(name):
        page.get_by_role("button", name=name, exact=True).first.click()

    def fill(key, value):
        page.locator(f'[name="{key}"]').fill(value)

    def layout(width):
        page.set_viewport_size({"width": width, "height": 880})
        assert page.evaluate("document.documentElement.scrollWidth <= innerWidth"), width

    email = secrets.token_hex(8) + "@example.test"
    password = secrets.token_urlsafe(20)
    click("Register")
    fill("name", "Mira Test")
    fill("email", email)
    fill("password", password)
    click("Create account")
    page.locator('[name="token"]').wait_for()
    mailbox = Path(os.environ["TEST_MAILBOX"])
    message = next(f for f in mailbox.glob("*.txt") if email in f.read_text())
    fill("token", message.read_text().split("Code: ")[1].strip())
    click("Verify code")
    fill("email", email)
    fill("password", password)
    click("Sign in")
    click("Continue")
    click("Java")
    click("Continue")
    click("Backend Developer")
    click("Continue")
    click("Save profile")
    click("Skip tour")
    page.get_by_text("Application activity").wait_for()
    for width in (360, 768, 1366):
        layout(width)
    click("Add application")
    fill("companyName", "Cedar Kite")
    fill("jobTitle", "Graduate Engineer")
    fill("salaryMin", "530000")
    fill("resumeVersion", "Backend v1")
    click("Save application")
    click("Board")
    page.get_by_text("Graduate Engineer").wait_for()
    page.locator("article[draggable]").drag_to(page.locator(".lane").nth(2))
    page.get_by_text("Moved to Under Review.").wait_for()
    page.locator(".lane").nth(2).get_by_role("combobox").select_option("Interview")
    page.get_by_text("Moved to Interview.").wait_for()
    page.locator(".lane").nth(5).get_by_role("button", name="Graduate Engineer").click()
    click("Timeline")
    page.get_by_text("Under Review → Interview", exact=False).wait_for()
    click("Details")
    click("Delete")
    page.get_by_text("Application moved to the recycle bin.").wait_for()
    click("Recycle bin")
    click("Restore")
    page.get_by_text("Application restored.").wait_for()
    click("Applications")
    click("Import CSV")
    page.locator('input[type=file]').set_input_files({
        "name": "jobs.csv", "mimeType": "text/csv",
        "buffer": b"companyName,jobTitle,status\r\nTest Clock,Developer,Saved\r\n"
    })
    click("Check file")
    click("Import 1 record")
    page.get_by_text("Test Clock", exact=False).wait_for()
    with page.expect_download() as file:
        page.get_by_text("Export CSV").click()
    assert "Graduate Engineer" in file.value.path().read_text()
    for name in ("List", "Table", "Board"):
        click(name)
        for width in (360, 768, 1366):
            layout(width)
    click("Dashboard")
    page.get_by_text("100%", exact=True).first.wait_for()
    click("Interviews")
    click("Schedule interview")
    page.get_by_role("button", name="Cedar Kite · Graduate Engineer", exact=False).click()
    start = datetime.now(ZoneInfo("Asia/Kolkata")) + timedelta(hours=3)
    fill("startsAt", start.strftime("%Y-%m-%dT%H:%M"))
    fill("notes", "Private prep")
    click("Save round")
    page.get_by_text("Round saved.", exact=True).wait_for()
    page.get_by_text("1440 min alert").wait_for()
    click("Dismiss")
    page.get_by_text("1440 min alert").wait_for(state="hidden")
    click("Technical interview · Cedar Kite")
    with page.expect_download() as calendar:
        page.get_by_text("Download ICS").click()
    event = calendar.value.path().read_text()
    assert "BEGIN:VEVENT" in event and "Private prep" not in event
    click("Cancel")
    click("Add round")
    page.locator('[name="kind"]').select_option("HR interview")
    fill("startsAt", (start + timedelta(hours=1)).strftime("%Y-%m-%dT%H:%M"))
    click("Save round")
    click("HR interview · Cedar Kite")
    page.locator('[name="state"]').select_option("Completed")
    fill("feedback", "Clear explanation")
    fill("result", "Passed")
    click("Save round")
    page.get_by_text("Result · Passed").wait_for()
    click("All rounds")
    page.get_by_text("Interview rounds · 2", exact=True).wait_for()
    for width in (360, 768, 1366):
        layout(width)
    click("Resumes")
    click("Resume builder")
    fill("collection", "Developer")
    fill("label", "Graduate v1")
    fill("name", "Mira Test")
    fill("contact", "mira@example.test")
    fill("skills", "Java, SQL")
    click("Create PDF")
    preview = page.get_by_role("img", name="Graduate v1 page 1")
    preview.wait_for()
    page.wait_for_function("document.querySelector('.pdf-view img')?.naturalWidth > 0")
    with page.expect_download() as resume:
        page.get_by_text("Download PDF", exact=True).click()
    pdf = resume.value.path().read_bytes()
    assert pdf.startswith(b"%PDF-")
    click("Close")
    click("Keyword check")
    page.get_by_label("Required keywords").fill("Java, SQL, Cloud, React")
    click("Check alignment")
    page.get_by_text("50% alignment").wait_for()
    click("Close")
    click("Link application")
    page.get_by_role("button", name="Cedar Kite · Graduate Engineer", exact=False).click()
    page.get_by_text("Linked Graduate v1", exact=False).wait_for()
    click("Add version")
    fill("label", "Graduate v2")
    page.locator('input[type=file]').set_input_files({
        "name": "second.pdf", "mimeType": "application/pdf", "buffer": pdf
    })
    click("Save PDF")
    page.get_by_role("img", name="Graduate v2 page 1").wait_for()
    click("Close")
    page.get_by_text("Version 2", exact=True).wait_for()
    for width in (360, 768, 1366):
        layout(width)
    click("Delete Graduate v2")
    page.get_by_text("Version deleted.", exact=True).wait_for()
    click("Find jobs")
    click("Matching and alerts")
    page.locator('select[name="level"]').select_option("Entry-Level")
    page.locator('[name="alerts"]').check()
    fill("threshold", "20")
    click("Save job preferences")
    page.get_by_text("Job preferences saved.", exact=True).wait_for()
    page.get_by_label("Search jobs").fill("Lantern")
    page.get_by_text("1 result ·", exact=False).wait_for()
    click("Save job")
    page.get_by_text("Job saved.", exact=True).wait_for()
    page.get_by_role("button", name="Remove bookmark", exact=True).wait_for()
    click("Saved jobs")
    click("Backend Developer")
    page.get_by_text("Preference alignment", exact=True).wait_for()
    page.locator('select[name="category"]').select_option("Misleading details")
    click("Submit report")
    page.get_by_text("Report recorded for review.", exact=True).wait_for()
    click("Track application")
    assert page.locator('[name="companyName"]').input_value() == "Cedar Lantern"
    assert page.locator('[name="status"]').input_value() == "Saved"
    click("Cancel")
    click("Remove bookmark")
    page.get_by_text("Bookmark removed.", exact=True).wait_for()
    click("Clear filters")
    click("Explore")
    page.get_by_text("Maple Current", exact=True).wait_for()
    for width in (360, 768, 1366):
        layout(width)
    click("Preparation")
    page.get_by_label("All roles").select_option("Java Developer")
    page.get_by_label("All topics").select_option("Java")
    page.get_by_text("3 prompts ·", exact=False).wait_for()
    page.get_by_text("Why can changing a HashMap", exact=False).click()
    page.get_by_label("Your answer").fill("A changed hash can lead to another bucket.")
    page.get_by_text("Review guidance").click()
    click("Ready")
    click("Save answer")
    page.get_by_text("Answer and self-review saved.").wait_for()
    click("HR")
    page.get_by_text("Tell me about yourself in one minute.").wait_for()
    click("Aptitude")
    click("Start quantitative reasoning")
    for index, option in enumerate([2, 0, 3, 1, 2, 0]):
        page.get_by_role("radio").nth(option).check()
        click("Submit test" if index == 5 else "Next question")
    page.get_by_text("5 of 6 correct").wait_for()
    page.get_by_label("Only missed questions").check()
    page.get_by_text("Correct answer · ₹720").wait_for()
    click("Done")
    page.reload()
    click("Open practice")
    page.get_by_text("Why can changing a HashMap", exact=False).click()
    assert page.get_by_label("Your answer").input_value() == "A changed hash can lead to another bucket."
    click("Cancel")
    click("Results")
    page.get_by_text("Quantitative reasoning", exact=True).click()
    page.get_by_text("5 of 6 correct").wait_for()
    click("Done")
    click("Progress")
    page.get_by_text("Aptitude score · 27.8%").wait_for()
    for width in (360, 768, 1366):
        layout(width)
    assert not errors, errors


if __name__ == "__main__":
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(executable_path=os.getenv("CHROMIUM"))
        tab = browser.new_page()
        try:
            exercise(tab)
            print("Pipeline browser test passed")
        finally:
            browser.close()
