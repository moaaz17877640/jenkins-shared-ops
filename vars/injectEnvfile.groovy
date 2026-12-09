import org.dcube.build.InjectEnvfile

def setupEnv(String envName, Map<String, String> files) {
    InjectEnvfile.setupEnv(this, envName, files)
}
