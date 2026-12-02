package com.example.data.templates

data class WorkflowTemplateItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val filePath: String,
    val badge: String,
    val yamlContent: String
)

object WorkflowTemplates {
    val all: List<WorkflowTemplateItem> = listOf(
        WorkflowTemplateItem(
            id = "gh_pages",
            title = "Deploy to GitHub Pages",
            subtitle = "Auto-publish static HTML/CSS/JS site on push or manual trigger",
            filePath = ".github/workflows/deploy-pages.yml",
            badge = "PAGES",
            yamlContent = """
name: Deploy to GitHub Pages

on:
  push:
    branches: ["main"]
  workflow_dispatch:

permissions:
  contents: read
  pages: write
  id-token: write

concurrency:
  group: "pages"
  cancel-in-progress: false

jobs:
  deploy:
    environment:
      name: github-pages
      url: ${'$'}{{ steps.deployment.outputs.page_url }}
    runs-on: ubuntu-latest
    steps:
      - name: Checkout
        uses: actions/checkout@v4
      - name: Setup Pages
        uses: actions/configure-pages@v5
      - name: Upload artifact
        uses: actions/upload-pages-artifact@v3
        with:
          path: '.'
      - name: Deploy to GitHub Pages
        id: deployment
        uses: actions/deploy-pages@v4
            """.trimIndent() + "\n"
        ),
        WorkflowTemplateItem(
            id = "node_ci",
            title = "Node.js Build & Test CI",
            subtitle = "Install dependencies, lint, build, and run tests on PRs & pushes",
            filePath = ".github/workflows/node-ci.yml",
            badge = "NODE",
            yamlContent = """
name: Node.js CI

on:
  push:
    branches: ["main"]
  pull_request:
    branches: ["main"]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Setup Node.js
        uses: actions/setup-node@v4
        with:
          node-version: '20'
          cache: 'npm'
      - run: npm ci
      - run: npm run build --if-present
      - run: npm test --if-present
            """.trimIndent() + "\n"
        ),
        WorkflowTemplateItem(
            id = "python_ci",
            title = "Python Lint & Pytest",
            subtitle = "Verify Python syntax with Ruff/Flake8 and execute Pytest suite",
            filePath = ".github/workflows/python-ci.yml",
            badge = "PYTHON",
            yamlContent = """
name: Python CI

on:
  push:
    branches: ["main"]
  pull_request:
    branches: ["main"]
  workflow_dispatch:

jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Setup Python
        uses: actions/setup-python@v5
        with:
          python-version: '3.12'
      - name: Install dependencies
        run: |
          python -m pip install --upgrade pip
          if [ -f requirements.txt ]; then pip install -r requirements.txt; fi
          pip install pytest ruff
      - name: Lint with ruff
        run: ruff check .
      - name: Run tests
        run: pytest
            """.trimIndent() + "\n"
        ),
        WorkflowTemplateItem(
            id = "android_ci",
            title = "Android Gradle Debug APK",
            subtitle = "Compile Kotlin/Android project, run JVM unit tests, and upload APK",
            filePath = ".github/workflows/android-ci.yml",
            badge = "ANDROID",
            yamlContent = """
name: Android CI

on:
  push:
    branches: ["main"]
  pull_request:
    branches: ["main"]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          java-version: '17'
          distribution: 'temurin'
      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4
      - name: Build Debug APK
        run: ./gradlew assembleDebug testDebugUnitTest
      - name: Upload APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: app-debug-apk
          path: app/build/outputs/apk/debug/*.apk
            """.trimIndent() + "\n"
        )
    )
}
