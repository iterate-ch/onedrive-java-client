# Java Client Library for OneDrive, OneDrive for Business & SharePoint

A lightweight Java client library for the [Microsoft Graph](https://learn.microsoft.com/en-us/graph/api/resources/onedrive) files API and the OneDrive and OneDrive for Business REST APIs.

[![Build](https://github.com/iterate-ch/onedrive-java-client/actions/workflows/build.yml/badge.svg)](https://github.com/iterate-ch/onedrive-java-client/actions/workflows/build.yml)

## Requirements

- Java 8 or later to use the library
- Java 9 or later and Maven to build it and run the tests (CI uses Java 17)

## Installation

Releases are published to a Maven repository on S3, not to Maven Central. Add the repository and the dependency to your `pom.xml`:

```xml
<repositories>
  <repository>
    <id>maven.cyberduck.io-release</id>
    <url>https://s3-eu-west-1.amazonaws.com/repo.maven.cyberduck.io/releases/</url>
  </repository>
</repositories>

<dependencies>
  <dependency>
    <groupId>ch.iterate.onedrive</groupId>
    <artifactId>onedrive-java-client</artifactId>
    <version>3.3.3</version>
  </dependency>
</dependencies>
```

Snapshots of the `develop` branch are available from `https://s3-eu-west-1.amazonaws.com/repo.maven.cyberduck.io/snapshots/`.

## Getting Started

### Connecting

Requests are sent through a `RequestExecutor`. The included `JavaNetRequestExecutor` uses `HttpURLConnection` and takes an OAuth access token, which you have to obtain yourself:

```java
RequestExecutor executor = new JavaNetRequestExecutor("YOUR_ACCESS_TOKEN");
```

Implement `RequestExecutor` to use another HTTP client or to refresh tokens.

#### Microsoft Graph

Extend `OneDriveGraphAPI` to supply the executor. Pass `null` for the signed-in user:

```java
OneDriveAPI api = new OneDriveGraphAPI(null) {
    @Override
    public RequestExecutor getExecutor() {
        return executor;
    }
};
```

Paths are resolved relative to `/me` by default. To access sites or other users, override `getBaseURL()` as shown in [SharePoint sites](#sharepoint-sites).

#### OneDrive

```java
OneDriveAPI api = new OneDriveBasicAPI(executor);
```

#### OneDrive for Business

Pass your SharePoint resource URL, including the trailing slash:

```java
OneDriveAPI api = new OneDriveBusinessAPI(executor, "https://example-my.sharepoint.com/");
```

### Drives and items

Files and folders are both represented by `DriveItem`. Creating one does not send a request:

```java
Drive drive = new Drive(api);                                  // Default drive
DriveItem root = drive.getRoot();
DriveItem byId = new DriveItem(drive, "ITEM_ID");
DriveItem byPath = new DriveItem(root, "Documents/report.txt"); // Relative to parent
```

Retrieve the metadata, optionally with a query to select or expand properties:

```java
DriveItem.Metadata metadata = byPath.getMetadata(null);
String name = metadata.getName();
Long size = metadata.getSize();
```

## Features

The operations on items are static methods in `Files`.

### List a folder

```java
Iterator<DriveItem.Metadata> children = Files.getFiles(root, new ODataQuery().top(100));
while (children.hasNext()) {
    DriveItem.Metadata child = children.next();
    System.out.println((child.isFolder() ? "Folder " : "File ") + child.getName());
}
```

Further pages are fetched as you iterate. Use `Files.search(root, "report")` to search instead.

### Download

```java
try (InputStream content = Files.download(byPath)) {
    // Read content
}
InputStream firstKilobyte = Files.download(byPath, "0-1023");
```

### Create and delete

```java
DriveItem.Metadata folder = Files.createFolder(root, "New folder");
DriveItem.Metadata file = Files.createFile(root, "empty.txt", "text/plain"); // Creates an empty file
Files.delete(byId);
```

### Upload

Upload content with an upload session. The file system info is optional:

```java
byte[] content = "Hello".getBytes(StandardCharsets.UTF_8);

FileSystemInfo info = new FileSystemInfo();
info.setLastModifiedDateTime(OffsetDateTime.now(ZoneOffset.UTC));

UploadSession session = Files.createUploadSession(new DriveItem(root, "hello.txt"), info);
OneDriveJsonObject result = session.uploadFragment(
        String.format("0-%d/%d", content.length - 1, content.length), content);
```

For larger files, call `uploadFragment` for each fragment in order. All fragments except the last must be a [multiple of 320 KiB](https://learn.microsoft.com/en-us/graph/api/driveitem-createuploadsession). The result is an `UploadSession` while more fragments are expected and a `DriveItem.Metadata` once the upload is complete.

### Copy

Copying runs on the server. Wait for it to complete with `await`:

```java
CopyOperation copy = new CopyOperation();
copy.rename("copy.txt");
copy.copy(root); // Target folder
Files.copy(byPath, copy).await(status -> System.out.println(status.getPercentage()));
```

### Rename and move

```java
PatchOperation patch = new PatchOperation();
patch.rename("renamed.txt");
patch.move(root); // Target folder
Files.patch(byPath, patch);
```

This sends a `PATCH` request, which `HttpURLConnection` does not support. Use your own `RequestExecutor` instead of `JavaNetRequestExecutor`.

### Versions

```java
for (DriveItemVersion version : Files.versions(byPath)) {
    System.out.println(version.getId() + " " + version.getLastModifiedDateTime());
}
InputStream previous = Files.downloadVersion(byPath, "VERSION_ID");
Files.restore(byPath, "VERSION_ID");
```

### Sharing links

```java
Permission permission = Files.createSharedLink(byPath, OneDriveSharingLink.Type.VIEW);
String url = permission.getLink().getWebUrl();
```

### Thumbnails

```java
OneDriveThumbnail thumbnail = new OneDriveThumbnail(api, "ITEM_ID", OneDriveThumbnailSize.SMALL);
String thumbnailUrl = thumbnail.getMetadata().getUrl();
InputStream image = thumbnail.download();
```

### Current user

```java
String email = OneDriveEmailAccount.getCurrentUserEmailAccount(api);
```

### SharePoint sites

Sites are not relative to a user, so use the root of Microsoft Graph as the base URL:

```java
OneDriveAPI graph = new OneDriveGraphAPI(null) {
    @Override
    public RequestExecutor getExecutor() {
        return executor;
    }

    @Override
    public String getBaseURL() {
        return "https://graph.microsoft.com/v1.0";
    }
};

Site site = Site.byPath(Site.byHostname(graph, "example.sharepoint.com"), "/sites/marketing");
Iterator<Drive.Metadata> libraries = Drives.getDrives(site);

// The drive of the signed-in user has to be addressed explicitly with this base URL
Drive myDrive = new Drive(User.getCurrent(graph));
```

### Error handling

Failed requests throw `OneDriveAPIException`, an `IOException` with the HTTP status available from `getResponseCode()`. Iterators throw the unchecked `OneDriveRuntimeException`, with the `OneDriveAPIException` as its cause.

## Limitations

The library does not obtain or refresh OAuth access tokens.

## Building

```bash
mvn clean install
```

## License

[Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.html)

Originally developed by [Nuxeo](https://www.nuxeo.com), now maintained by [iterate GmbH](https://github.com/iterate-ch).
