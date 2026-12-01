# Prompt Vault: User Manual

A step-by-step guide. You don't need to know anything about programming to follow it. Each chapter covers one part of the app, with pictures of the real screens. Read Chapter 1 first, then jump to whatever you need.

A nicer printable version of this manual is in [USER_MANUAL.pdf](USER_MANUAL.pdf).

## Quick map

| I want to... | Go to |
|---|---|
| open the app for the first time | [1.2 Opening the app](#12-opening-the-app) |
| learn what each part of the screen does | [1.3 Finding your way around](#13-finding-your-way-around) and [2 The Library](#2-the-library) |
| write and save a new prompt | [2.1 Make a new prompt](#21-make-a-new-prompt) |
| find a prompt I wrote before | [2.3 Find a prompt](#23-find-a-prompt) |
| get back an older version of a prompt | [3.2 Bring back an old version](#32-bring-back-an-old-version) |
| give the AI my project's files | [4.1 Make a context file](#41-make-a-context-file) |
| make my AI helper follow my rules | [5.1 Put prompts into a project](#51-put-prompts-into-a-project) |
| switch to dark mode | [6.1 Settings](#61-settings) |
| fix a problem | [7 Questions and problems](#7-questions-and-problems) |

---

## 1. Getting started

### 1.1 What is Prompt Vault?

When you use an AI helper to write code (like Claude Code, Cursor or Copilot), you type instructions for it. Those instructions are called **prompts**. Good prompts take time to write, so it's a shame to lose them. Prompt Vault is a safe box for your prompts. It helps you:

- **keep** your best prompts in one place,
- **remember** every older version of a prompt,
- **pack** your project's files together with a prompt, so the AI understands your project,
- **put** your prompts into the special files that AI helpers read.

> **Private by design.** Everything stays on your computer. There is no account, no internet connection and no password.

### 1.2 Opening the app

**On a Mac** (Apple Silicon: M1, M2, M3, M4 and newer)

1. Unzip **Prompt Vault - Mac.zip** and drag **Prompt Vault.app** into your Applications folder.
2. Double-click **Prompt Vault**.
3. The first time, macOS may say it can't check the app. Click **Done**, open **System Settings → Privacy & Security**, scroll down and click **Open Anyway**. You only do this once.

**On Windows**

1. Unzip **Prompt Vault - Windows.zip** (right-click it, then **Extract All**).
2. Open the **Prompt Vault** folder and double-click **Prompt Vault.exe**.
3. If Windows says **Windows protected your PC**, click **More info**, then **Run anyway**. It only asks the first time.

Java is built into both versions, so you don't need to install anything else. The first time you open the app it is empty. That's normal.

### 1.3 Finding your way around

![The Overview screen, with its main parts numbered](docs/screenshots/overview-numbered.png)

| # | Part | What it does |
|---|---|---|
| 1 | Menu | Click any item to go there: Overview, Library, History, Context Builder or Agent Files. |
| 2 | Categories | Shows only prompts of one kind, like *Testing*. **Starred** shows your favourites. |
| 3 | Quick actions | Shortcuts to the four things people do most. |
| 4 | Recently edited | Your newest prompts. The copy button on the right copies one in a single click. |
| 5 | New prompt | Starts a new prompt straight away. |
| 6 | Sun / moon button | Switches between light mode and dark mode. |

When you do something, like saving, a small message pops up at the bottom for a moment to tell you it worked.

### 1.4 Try the example prompts first

Not sure where to start? Load some ready-made prompts to play with.

1. Go to **Overview**.
2. Click **Add example prompts**.
3. Four prompts appear with a small **example** tag. You can remove them any time in **Settings**.

---

## 2. The Library

The Library is where all your prompts live. The list is in the middle, and the prompt you click opens on the right.

![The Library screen, with its main parts numbered](docs/screenshots/library-numbered.png)

| # | Part | What it does |
|---|---|---|
| 1 | Menu | You are in the Library. The numbers show how many prompts each place has. |
| 2 | + button | Makes a new prompt. |
| 3 | Search box | Finds prompts by title, description, text or tag. |
| 4 | Filters | Show one category, or (with the star next to it) only starred prompts. |
| 5 | Title and description | The name of the prompt and one line about it. |
| 6 | Category and tags | Help you sort and find prompts later. |
| 7 | Star, History, Copy, Delete | Mark as favourite, see older versions, copy the text, or delete it. |
| 8 | Save | Saves your changes. It lights up when there is something to save. |
| 9 | Prompt text | The big box where you write the prompt itself. |
| 10 | Length | How long the prompt is, in **chars** (letters) and **tokens**. |
| 11 | Theme | Switches between light and dark mode. |

### 2.1 Make a new prompt

1. Click the **+** button next to the word *Library*.
2. Type a **title** at the top, for example *Fix my bug*.
3. Type a short **description** under it. You can skip this.
4. Pick a **Category**, or type a new one.
5. Add **Tags** if you like, separated by commas: `java, bugs`.
6. Write your prompt in the big box.
7. Click **Save**.

The title and the big box must not be empty. If they are, the app tells you what's missing.

### 2.2 Change a prompt

1. Click the prompt in the list.
2. Change anything you want. The word **Unsaved** appears at the top.
3. Click **Save**. Changed your mind? Click **Discard** instead.

> **You won't lose work by accident.** If you try to leave a prompt without saving, the app asks first. If you delete a prompt, it asks first too, because deleting can't be undone.

### 2.3 Find a prompt

- Type in the **Search** box. It looks in titles, descriptions, prompt text and tags.
- Use the **All categories** menu to show just one category.
- Click the **star** button next to it to show only starred prompts.

### 2.4 Writing help

While you type in the big box, a small list can pop up with suggestions. Nothing is sent anywhere: the suggestions come from your own prompts and a few built-in blocks of text.

![A suggestion list popping up while typing](docs/screenshots/suggestions.png)

| You type | You get |
|---|---|
| 3 or more letters, like `main` | Words you have used before, like *maintainability* |
| `/` then a word, like `/rules` | A ready-made block of text |
| `@` then a name, like `@Stud` | A file name from the project open in the Context Builder |

- Press **Tab** to use the suggestion. After choosing one with the arrow keys, **Enter** works too; otherwise **Enter** just starts a new line.
- Press the **↑** and **↓** arrows to choose a different one.
- Press **Esc** to close the list, or **Ctrl + Space** to open it yourself.
- Ready-made blocks: `/rules`, `/steps`, `/format`, `/done`, `/tests`, `/review`, `/context`, `/constraints`.

> **What are tokens?** Tokens are the small pieces of text an AI reads. A short word is about one token. The app guesses the number of tokens as the number of letters divided by 4.

---

## 3. History: going back in time

Every time you save a change to a prompt's text, Prompt Vault keeps the old text as a version. You never lose it, and you can always see exactly what changed.

![The History screen](docs/screenshots/history-light.png)

### 3.1 See what changed

1. Click **History** in the menu.
2. Click a prompt on the left.
3. In the middle you see its versions: **current**, **v2**, **v1** and so on.
4. Click a version. On the right you see what changed: **green lines with +** were added and **red lines with −** were removed.
5. Use the two menus at the top to compare any two versions.

### 3.2 Bring back an old version

1. Pick the old version in the first menu at the top.
2. Click **Restore Version**.
3. Click **Restore version** again to confirm.

> **Restoring is safe.** The text you had before is saved as a new version first, so you can always switch back.

---

## 4. Context Builder: packing files for the AI

An AI helper works better when it can see your code. The Context Builder puts your instructions and the files you choose into **one file** that you can give to the AI.

![The Context Builder](docs/screenshots/context-light.png)

### 4.1 Make a context file

1. Click **Context Builder** in the menu.
2. Click **Open folder** and choose your project folder. Just want to try it? Click **Try the sample project**, or choose the **sample-project** folder that comes with Prompt Vault.
3. **Tick the boxes** of the files you want. Ticking a folder ticks everything inside it. **Select all** ticks everything and **Clear** unticks everything.
4. On the right, write what you want the AI to do, or pick a saved prompt from **Start from a prompt**.
5. Click **Preview** to see the finished file.
6. Click **Copy Markdown** to copy it, or **Export .md** to save it as a file.

At the bottom right you can see how many **files** you picked, how big they are, and about how many **tokens** they use.

### 4.2 Hiding files from the list

- Move your mouse over a file and click the small **×**.
- Or click files to highlight them and press **Delete**.
- Click **Restore removed** to bring hidden files back.

> **Nothing is deleted.** Hiding a file only takes it off the list. It is never deleted from your computer.

### 4.3 Files that are skipped for you

Some files are never useful to the AI, or should never be shared, so the app leaves them out on its own:

| What | Why |
|---|---|
| Folders like `.git`, `target`, `node_modules`, `.idea` | Tool and build files, not your code |
| Pictures, videos, zip files and other non-text files | The AI can't read them as text |
| Very big files (over 512 KB) | They would use up too many tokens |
| `.env` files, `.pem` keys and SSH keys | They can hold secret passwords and keys |
| Files Prompt Vault exported before | So an export never ends up inside the next one |

---

## 5. Agent Files: teaching your AI helper the rules

AI coding helpers read a special file in your project before they start work. Prompt Vault can write your prompts into that file for you, and tell you when it gets out of date.

| AI helper | File it reads |
|---|---|
| Claude Code | `CLAUDE.md` |
| Cursor | `.cursorrules` |
| GitHub Copilot | `.github/copilot-instructions.md` |
| Codex | `AGENTS.md` |

![Agent Files showing a file that was edited in the project](docs/screenshots/agents-drift.png)

### 5.1 Put prompts into a project

1. Click **Agent Files** in the menu.
2. Click **Install to a project** (or the **+** button).
3. Choose the **project folder**.
4. Choose the **Tool**, which means the AI helper you use.
5. Tick the prompts you want to put in.
6. Look at the **Preview** to see the file.
7. Click **Install**. The AI helper will read the file the next time it starts.

### 5.2 What the labels mean

| You see | It means | What to do |
|---|---|---|
| **In sync** | Everything matches. | Nothing. |
| **Edited in project** | Someone changed the file by hand. | **Overwrite file** to put your prompts back, or **Stop syncing** to keep their changes. |
| **Prompts changed** | You changed one of those prompts in the Library. | Click **Update file**. |
| **File missing** | The file was deleted. | Click **Recreate file**. |

- The **refresh** button checks the file again.
- **Edit prompts** lets you choose different prompts for this file.
- **Stop syncing** makes Prompt Vault stop watching the file. The file stays in your project.

> **Safety copy.** If Prompt Vault ever has to replace text you wrote yourself, it first saves a copy with `.bak` on the end, like `CLAUDE.md.bak`. An older backup is never replaced: the next one is called `CLAUDE.md.2.bak`. Nothing is lost.

---

## 6. Settings and shortcuts

### 6.1 Settings

Click **Settings** at the bottom of the menu.

![The Settings screen](docs/screenshots/settings.png)

| Setting | What it does |
|---|---|
| **Theme** | Light or Dark. The app remembers your choice. |
| **Example prompts** | Add the 4 examples, or remove them. Your own prompts are never touched. |
| **Database** | Shows where your prompts are saved. **Copy path** copies the location. |
| **Storage** | How many prompts and versions you have. |

### 6.2 Keyboard shortcuts

Use **Cmd** on a Mac and **Ctrl** on Windows.

| Press | To | Press | To |
|---|---|---|---|
| Cmd/Ctrl + **N** | Make a new prompt | Cmd/Ctrl + **1** | Go to Overview |
| Cmd/Ctrl + **S** | Save the prompt | Cmd/Ctrl + **2** | Go to Library |
| Cmd/Ctrl + **F** | Search your prompts | Cmd/Ctrl + **3** | Go to History |
| **Ctrl + Space** | Show writing suggestions | Cmd/Ctrl + **4** | Go to Context Builder |
| | | Cmd/Ctrl + **5** | Go to Agent Files |

---

## 7. Questions and problems

**Where are my prompts saved?**
On your own computer, in one file. **Settings → Database** shows exactly where. To back up your prompts, copy that file somewhere safe.

**Does it need the internet?**
No. It works completely offline.

**I deleted a prompt by mistake. Can I get it back?**
No. That's why the app asks *Are you sure?* first. A prompt you only *changed* can always be brought back in **History**.

**It won't open on Windows.**
Make sure you unzipped **Prompt Vault - Windows.zip** first: the app can't start from inside the zip. It has Java built in, so you don't need to install anything. (Only if you were given **prompt-vault.jar** instead: install **Temurin 21** from adoptium.net, then double-click the jar.)

**On a Mac it says the app can't be opened.**
The app isn't signed with a paid Apple certificate, so macOS is careful the first time. Open **System Settings → Privacy & Security** and click **Open Anyway**. If it says *Java Application launch failed*, use **Prompt Vault.app** instead of the `.jar` file.

**Which Macs does it run on?**
The Mac version is built for Apple Silicon Macs (M1, M2, M3, M4 and newer).
