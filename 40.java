// Smart Contract for Product Tracking
pragma solidity ^0.8.0;

contract SupplyChain {
    struct Product {
        string id;
        address manufacturer;
        address currentOwner;
        uint256 creationDate;
        ProductStep[] history;
    }

    struct ProductStep {
        address actor;
        string action;
        uint256 timestamp;
        string location;
        string metadataHash;
    }

    mapping(string => Product) public products;
    address[] public authorizedEntities;

    event ProductCreated(string indexed productId);
    event ProductUpdated(string indexed productId, string action);

    modifier onlyAuthorized() {
        require(isAuthorized(msg.sender), "Unauthorized entity");
        _;
    }

    function createProduct(string memory _id, string memory _metadataHash) public {
        products[_id] = Product({
            id: _id,
            manufacturer: msg.sender,
            currentOwner: msg.sender,
            creationDate: block.timestamp,
            history: new ProductStep[](0)
        });
        
        addStep(_id, "Manufactured", _metadataHash);
        emit ProductCreated(_id);
    }

    function transferOwnership(string memory _id, address _newOwner, string memory _metadataHash) public onlyAuthorized {
        Product storage product = products[_id];
        product.currentOwner = _newOwner;
        addStep(_id, "Transfer", _metadataHash);
    }

    function addStep(string memory _id, string memory _action, string memory _metadataHash) private {
        products[_id].history.push(ProductStep({
            actor: msg.sender,
            action: _action,
            timestamp: block.timestamp,
            location: "GPS Coordinates",
            metadataHash: _metadataHash
        }));
        emit ProductUpdated(_id, _action);
    }

    function verifyProduct(string memory _id) public view returns (bool) {
        return products[_id].creationDate > 0;
    }

    function getHistory(string memory _id) public view returns (ProductStep[] memory) {
        return products[_id].history;
    }

    function isAuthorized(address _entity) private view returns (bool) {
        for (uint i = 0; i < authorizedEntities.length; i++) {
            if (authorizedEntities[i] == _entity) {
                return true;
            }
        }
        return false;
    }
}
// React.js Component for Product Tracking
function ProductJourney({ productId }) {
    const [history, setHistory] = useState([]);

    useEffect(() => {
        async function fetchHistory() {
            const contract = await getContract();
            const productHistory = await contract.methods.getHistory(productId).call();
            setHistory(productHistory);
        }
        fetchHistory();
    }, [productId]);

    return (
        <div className="timeline">
            {history.map((step, index) => (
                <div key={index} className="timeline-item">
                    <h3>{step.action}</h3>
                    <p>Date: {new Date(step.timestamp * 1000).toLocaleString()}</p>
                    <p>Location: {step.location}</p>
                    <a href={`https://ipfs.io/ipfs/${step.metadataHash}`} 
                       target="_blank" 
                       rel="noopener noreferrer">
                        View Documentation
                    </a>
                </div>
            ))}
        </div>
    );
}
// IoT Sensor Data Integration
public class SensorDataHandler {
    private final Web3j web3;
    private final Credentials credentials;
    
    public void logTemperature(String productId, double temp) {
        String metadata = createMetadataJson(temp);
        String ipfsHash = IPFS.upload(metadata);
        
        SmartContract contract = SmartContract.load(
            contractAddress, web3, credentials, gasPrice, gasLimit
        );
        
        TransactionReceipt receipt = contract.addStep(
            productId, "Temperature Check", ipfsHash
        ).send();
    }
}