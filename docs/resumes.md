# Private resumes

Use the signed-in development workspace with fictional information. The hosted demo has separate data and cannot access these documents.

## Save and link a version

1. Open **Resumes** in the sidebar or mobile menu. Choose **Upload PDF** or **Resume builder**. The builder creates a simple, selectable-text PDF from your entries. The built-in font covers Western European text. For other scripts, upload an existing PDF. The builder does not invent content or save editable drafts.
2. Use a collection such as Backend to group revisions. Give each PDF a unique label such as Backend v2. Choosing an existing fileless label also attaches the PDF to any applications already referencing that label. Version numbers increase within a collection and stay distinct after deletion.
3. Use **Preview** to page through private images and **Download** to keep the original PDF. **Link application** lets you search and attach the version to a role. You can also choose a version label from application details.
4. To delete a file, first remove its label from all linked applications, including any in the recycle bin. Restore recycled records to edit them. File deletion is permanent. Privacy export includes file metadata. Download each PDF separately before deleting the account.

## Estimated keyword alignment

Choose **Keyword check**. Enter skills or import the required skills from one of your applications. Separate terms with commas, semicolons or new lines. Up to 100 unique terms are supported with 120 characters per term. Matching ignores case and repeated whitespace and looks for literal terms in extracted text. Each term counts once. The percentage is matched terms divided by unique required terms, rounded to one decimal. An empty list or unreadable PDF gives no score. The dashboard shows the last check while you remain in the workspace.

A keyword score cannot predict an employer's assessment. Review synonyms, spelling and formatting before concluding a skill is missing. Image-only documents have no OCR. No external AI or third party receives text for these checks.

## Pilot limits and operations

The V8 migration stores original PDFs and extracted text in the same private relational database as the application. This avoids public object URLs. Account deletion cascades to these records. RESUME_LIMIT defaults to 20 files including generated PDFs and all versions. Operators can lower it to any integer from 1 to 20. Each file is limited to 5 MiB and 20 pages. The page cap bounds preview and extraction work. The database may require over 100 MiB per fully used account, plus backups and indexing. Free capacity is shared and unverified.

The server checks MIME type, extension, PDF boundaries, parser acceptance, page bounds, encryption and selected active content. Forms and embedded attachments are rejected. These checks do not guarantee a file is harmless. Two concurrent parser slots limit concurrency, but the parser runs inside the application. Before public uploads, isolate parsing with CPU, time and memory limits, add malware scanning, verify private encrypted backups, test restore and audit dependencies. Use only trusted test PDFs in this pilot.

Run the existing Java and React suites and the [browser test](pipeline.md#browser-regression-check). The browser test creates, previews, downloads, matches, links, reuploads and deletes a version against PostgreSQL. Unit and API checks cover invalid and oversized files, quotas, active content, ownership and missing denominators.
