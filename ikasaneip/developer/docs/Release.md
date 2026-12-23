[../](../../../README.md)
![Ikasan](quickstart-images/Ikasan-title-transparent.png)
# Release Instructions
The following are the standard instructions for an Ikasan binary release.
 
- Create new branch 'release/3.3.0' from the branch to be released. 
  ```
  git checkout -b release/3.3.0
  ```
- Check you are on the correct release/3.3.0 branch

  ```
  git branch -a -vvv
  * release/3.3.0  
  ```
  
- Update all references to 3.3.0-SNAPSHOT to version you are releasing ie. 3.3.0

   ```
   mvn versions:set -DnewVersion=3.3.0 -DprocessAllModules -DgenerateBackupPoms=false
   ```
- Update reference in md files by searching for 3.3.0-SNAPSHOT using an IDE's find/replaceAll.

  Check to confirm the expected changes in all files
    ```
    git status
    ```
    Here you should see all files that you expect to have been modified.

- Commit all changes 
  ```
    git commit -a -m 'Update references to 3.3.0'
   ``` 

- Tag the changes and push to the remote repository. 
  ```
    git tag -a ikasaneip-3.3.0 -m "tag 3.3.0"
    git tag --list
    git push origin ikasaneip-3.3.0
   ``` 
   This new tag is picked up by the [Build](../../../.github/workflows/build.yml) workflow in GitHub Actions, which
   builds it and then signs it and uploads it to the Central Portal (the "Release to Maven Central" job).
   The tagged commit must contain `.github/workflows/build.yml`, as GitHub Actions runs the workflow from the tagged commit.

- Check the Build run for the tag at https://github.com/ikasanEIP/ikasan/actions for a successful build and release.

- Publish the release in the Central Portal. The upload is not published automatically.
    Open in a browser and login to https://central.sonatype.com/publishing/deployments
    Find the Ikasan deployment and check it has passed validation
    Finally select Publish
 
- Update to the next SNAPSHOT version
   Update references in pom.xmls
    ```
    mvn versions:set -DnewVersion=3.4.0-SNAPSHOT -DprocessAllModules -DgenerateBackupPoms=false
    ```
- Update reference in md files by searching for 3.3.0 using an IDE's find/replaceAll.

- Check to confirm the expected changes in all files
    ```
    git status
    ```

- Commit all changes
  ```
  git commit -a -m 'Update references to 3.4.0-SNAPSHOT'
  push
  ```

- In GitHub, rename the release/3.3.0 branch to 3.4.x and change to be the default branch
