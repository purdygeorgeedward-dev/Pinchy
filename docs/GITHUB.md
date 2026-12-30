# GitHub in Pinchy

Added December 30, 2026, for version 0.1.0-alpha.4. Written from the code. **Not yet tried on a phone.**

Pinchy can show your GitHub repositories as drives, and can send files and folders to them from the phone. Each upload is a commit.

## Make a token

GitHub only lets an app write to your repositories with a token.

1. In Pinchy, open the side menu, tap **Add storage**, then **GitHub**.
2. Tap **Make a token on GitHub** and sign in. This opens the new fine-grained token page. You can also get there on github.com: profile picture, **Settings**, **Developer settings**, **Personal access tokens**, **Fine-grained tokens**, **Generate new token**.
3. Give it a name and choose an expiration.
4. Under **Repository access**, choose **All repositories**, or **Only select repositories** and pick them.
5. Under **Permissions**, set **Contents** to **Read and write**. Add **Workflows** too if you will upload files into `.github/workflows`.
6. Tap **Generate token** and copy it. GitHub shows it only once.

## Connect

Paste the token into Pinchy and tap **Connect**. Every repository that your account owns and that the token can see appears as a drive in the side menu. Repositories owned by other people or organizations are not listed.

- **Refresh repositories:** open Add storage, GitHub again. Leave the token empty to keep it. A drive you removed comes back.
- **A new token** (after one expires): paste it in the same place.
- **Disconnect:** the same screen. It removes the token and the GitHub drives from the phone. To cancel the token itself, delete it on GitHub.

The token is stored encrypted, with a key kept by Android on this phone. It is only sent to `api.github.com`.

## Drives

- Open a drive to browse the repository. It shows the default branch.
- Long press a drive in the side menu to rename it, pick another branch or remove it.
- Open and copy files from a drive to the phone as usual.
- **New folder** commits an empty `.gitkeep` file, because Git has no empty folders.
- **New file**, and saving in the text editor, commit that one file.
- File dates are not shown. Previews are not downloaded, to save mobile data.

## Push to GitHub

1. Select files or folders (long press), open the menu, tap **Push to GitHub**.
2. Choose the repository and branch. Type a folder, or tap **Browse folders**. Empty means the top of the repository.
3. Write a commit message and tap **Push**.

Copying something and pasting it into a GitHub drive opens the same box, already filled in.

What happens:

- Everything goes in **one commit**. In an empty repository the first file is its own commit.
- Files that are already the same on GitHub are not sent again.
- If files would be replaced, Pinchy lists them and asks. Older versions stay in the history.
- Nothing is deleted on GitHub or on the phone. Cut and paste into a drive keeps the originals.
- A folder keeps its name and its contents. `.git` folders, empty folders, links and special files are left out. Hidden files go along.
- `.gitignore` is **not** applied. Check what you select before pushing to a public repository, and never push signing keys or tokens.

## Limits

- No deleting, moving or renaming on GitHub yet.
- 100 MB for each file (GitHub's limit).
- Select the entire folder if you want. Pinchy stages changed files in groups of up to 50, reports **Sending batch 1 of 3 (50 files)** (for 101–150 changed files; the last batch reports its actual remaining count), and sends the next batch automatically. Existing identical files are skipped. The final branch update still uses one commit for the staged upload (except the first file of an empty repository).
- Write requests are serialized and separated by at least 1.1 seconds after the preceding write completes, with a conservative rolling budget of 450 writes per hour across Pinchy jobs. This reserves headroom under GitHub's usual 80 content-generating requests per minute and 500 per hour. Other apps and GitHub activity share your account quota, so a throttle can still occur.
- Pinchy honors `Retry-After` and primary reset headers, pauses all its GitHub requests for a server-requested cooldown (up to 65 minutes automatically), displays the remaining wait in the cancellable transfer notification, and resumes the same batch. Secondary throttling without a header uses exponential backoff; persistent or unusually long throttling is reported rather than repeatedly hammering GitHub. The active transfer must remain running; force-stopping the app interrupts it. Retry reskips unchanged committed files and does not delete local files.
- See [GitHub's REST best practices](https://docs.github.com/en/rest/using-the-rest-api/best-practices-for-using-the-rest-api) and [rate limits](https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api).
- A folder on GitHub with more than 1,000 files shows only the first 1,000.
- Keep Pinchy's notification until the push finishes.

## Errors

| Message | What to do |
|---|---|
| GitHub did not accept the token | Make a new token and paste it in Add storage, GitHub |
| GitHub refused | Check the token's permissions: Contents read and write, and Workflows for workflow files |
| Not found on GitHub, or the token can't see it | Add the repository to the token's repository access |
| Can't reach GitHub | Check the connection and tap Retry |

## Bookmarks

To pin any folder, including the top of a drive or of phone storage: open it, then menu, **Add bookmark**. For a folder in a list, use its own menu. Bookmarks appear in the side menu; long press one to rename, change or remove it. A bookmark of a drive's top now takes the drive's name.
