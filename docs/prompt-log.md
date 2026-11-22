# Prompt Log

Rules: at least 5 entries in Phase 1, including 2 where the first AI answer was wrong and the prompt was improved. Be honest. Full prompts for each entry are listed below the table.

| Date | Author | Stage | Tool and model | Prompt | Summary of answer | Verdict (accepted, fixed, rejected) and why |
|------|--------|-------|----------------|--------|-------------------|---------------------------------------------|
| 2026-11-21 | Ahmed | DevOps foundation | Claude (Sonnet 5.5) | See Prompt 1 below: structured request for a Spring Boot repo foundation with Docker, compose and CI files. | A zip with a Spring Boot app, Dockerfile, docker-compose.yml, CI workflow, README and upload steps. | Fixed: the AI warned that the .github folder might not upload, but did not say that .gitignore, .dockerignore and .env.example would also be skipped because they are hidden files. I found them missing in the repo and created them manually with Add file > Create new file. |
| 2026-11-21 | Ahmed | DevOps foundation | Claude (Sonnet 5.5) | See Prompt 2 below: improved prompt that lists the hidden dot-files. | A file list marked upload or create manually, full file contents. | Accepted: the answer now marks every dot-file as create manually. |

## Full prompts

### Prompt 1

Role: You are a DevOps engineer helping a student set up a project github repository.

Context: I am the DevOps lead of a 4-person team building "PayLink", a Spring Boot java bill-payment backend with a PostgreSQL database. I need the repository foundation for Phase 1: a Dockerfile, a docker-compose.yml that starts the app and the database, a GitHub Actions CI workflow, builds and tests on every push, a README, and the docs folders. I will put the files in my GitHub repository using the GitHub website not with commands.

Constraints:
- I do not use git commands. Every step must be done in the GitHub website.
- The app only needs one health endpoint and one test for now.
- Use PostgreSQL and keep database passwords out of the code.

Output: the files as a ready-to-upload project

### Prompt 2

Role: You are a DevOps mentor helping a student who only uses the GitHub website and never uses git commands.

Context: I am the DevOps lead of a 4-person university team building "PayLink", a Spring Boot java bill-payment backend. I need a repository foundation: Dockerfile, docker-compose.yml, a GitHub Actions CI workflow, .gitignore, .dockerignore, .env.example, README, and docs folders. I will upload your files through the GitHub website (Add file > Upload files).

Constraints:
- Browser drag-and-drop upload may skip hidden files and folders that start with a dot (.gitignore, .dockerignore, .env.example, .github/). List every dot-file in your output.
- No git commands anywhere. Every step must be done in the GitHub website.
- Do not assume my repo protection settings. My repo is private on a free plan, wait until the TA mail me back.

Output: 
1. a file list marked "upload" or "create manually"
2. the full contents of every file
